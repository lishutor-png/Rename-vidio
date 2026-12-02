package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.RenameNumberingEngine
import com.example.model.RenumberFlowState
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
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite

@Composable
fun RenumberPreparingDialog(
  state: RenumberFlowState.PreparingPreview,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    title = {
      Text(
        text = "Memeriksa Kesiapan Renumber…",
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
          text = "Memvalidasi izin SAF, ketersediaan file, dan potensi konflik nama untuk tag \"${state.tag.name}\" (${state.totalCount} video).",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }
    },
    confirmButton = {},
  )
}

@Composable
fun RenumberPreviewDialog(
  state: RenumberFlowState.PreviewReady,
  onBackToEditor: () -> Unit,
  onCancelFlow: () -> Unit,
  onConfirmApply: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onBackToEditor,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("renumber_preview_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.SwapVert,
          contentDescription = null,
          tint = GoldenAmber,
        )
        Text(
          text = stringResource(R.string.renumber_preview_title),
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
              text = "${state.changedCount} video berubah",
              style = MaterialTheme.typography.labelMedium,
              color = ElectricBlueBright,
              modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("renumber_preview_changed_count"),
            )
          }
        }

        Text(
          text = "Pertukaran nomor diproses aman dalam 2 tahap melalui nama sementara unik sehingga file tidak saling menimpa.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp)
            .testTag("renumber_preview_list"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(state.items, key = { it.video.internalVideoId ?: it.video.uriString }) { item ->
            val oldNumLabel = item.oldNumber?.let { "#${RenameNumberingEngine.formatSequenceNumber(it)}" } ?: "Baru"
            val newNumLabel = "#${RenameNumberingEngine.formatSequenceNumber(item.newNumber)}"
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (item.hasChange) NavyCard else NavyCardElevated.copy(alpha = 0.6f),
              border = BorderStroke(
                1.dp,
                if (item.hasChange) GoldenAmber.copy(alpha = 0.4f) else NavyBorder,
              ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "$oldNumLabel → $newNumLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.hasChange) GoldenAmber else EmeraldSuccess,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text = if (item.hasChange) "Diubah" else "Tetap",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.hasChange) ElectricBlueBright else TextSecondary,
                  )
                }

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
                    tint = if (item.hasChange) GoldenAmber else EmeraldSuccess,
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
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onConfirmApply,
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("renumber_preview_confirm_button"),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = ElectricBlue,
            contentColor = TextWhite,
          ),
        ) {
          Text(
            text = stringResource(R.string.action_confirm_apply_order),
            fontWeight = FontWeight.Bold,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onBackToEditor,
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("renumber_preview_back_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, NavyBorder),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Text(
              text = stringResource(R.string.action_back),
              color = TextWhite,
            )
          }

          TextButton(
            onClick = onCancelFlow,
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("renumber_preview_cancel_button"),
          ) {
            Text(
              text = stringResource(R.string.action_cancel_order),
              color = TextSecondary,
            )
          }
        }
      }
    },
  )
}

@Composable
fun RenumberProgressDialog(
  state: RenumberFlowState.Running,
) {
  val progress = (state.currentIndex.toFloat() / state.totalCount.coerceAtLeast(1).toFloat())
    .coerceIn(0f, 1f)

  AlertDialog(
    onDismissRequest = {},
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("renumber_progress_dialog"),
    title = {
      Text(
        text = "Menerapkan Urutan Aman…",
        style = MaterialTheme.typography.titleLarge,
        color = TextWhite,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "${state.stageLabel} (${state.currentIndex}/${state.totalCount})",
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
fun RenumberResultDialog(
  state: RenumberFlowState.Completed,
  onDismiss: () -> Unit,
) {
  val hasAbort = state.abortedReason != null || state.failedCount > 0

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("renumber_result_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = if (!hasAbort) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
          contentDescription = null,
          tint = if (!hasAbort) EmeraldSuccess else GoldenAmber,
        )
        Text(
          text = if (!hasAbort) "Urutan & Nomor Diterapkan" else "Laporan Pemulihan Batch",
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.abortedReason != null) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = ErrorContainerDark,
            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.55f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("renumber_aborted_banner"),
          ) {
            Text(
              text = state.abortedReason,
              style = MaterialTheme.typography.bodySmall,
              color = TextWhite,
              modifier = Modifier.padding(10.dp),
            )
          }
        }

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
              Text("Selesai", style = MaterialTheme.typography.labelSmall, color = EmeraldSuccess)
              Text(
                text = "${state.successCount} file",
                style = MaterialTheme.typography.titleMedium,
                color = TextWhite,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("renumber_success_count"),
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
            Column(modifier = Modifier.padding(10.dp)) {
              Text(
                text = if (state.recoveredCount > 0) "Dipulihkan" else "Gagal",
                style = MaterialTheme.typography.labelSmall,
                color = if (state.failedCount > 0) ErrorCoral else TextSecondary,
              )
              Text(
                text = if (state.recoveryEntries.isNotEmpty()) {
                  "${state.recoveredCount} pulih / ${state.unrecoveredTempCount} temp"
                } else {
                  "${state.failedCount} file"
                },
                style = MaterialTheme.typography.titleSmall,
                color = TextWhite,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("renumber_recovery_summary"),
              )
            }
          }
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 250.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(state.results) { item ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = NavyCard,
              border = BorderStroke(
                1.dp,
                when {
                  item.succeeded -> EmeraldSuccess.copy(alpha = 0.35f)
                  item.recoveredToOriginal -> GoldenAmber.copy(alpha = 0.45f)
                  else -> ErrorCoral.copy(alpha = 0.5f)
                },
              ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Text(
                  text = item.originalName,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "File aktif: ${item.actualPhysicalName}",
                  style = MaterialTheme.typography.titleSmall,
                  color = TextWhite,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (item.errorMessage != null) {
                  Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.recoveredToOriginal) GoldenAmber else ErrorCoral,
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
          .testTag("close_renumber_result_button"),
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
fun RenumberConflictDialog(
  state: RenumberFlowState.ConflictDetected,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("renumber_conflict_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.ErrorOutline,
          contentDescription = null,
          tint = ErrorCoral,
        )
        Text(
          text = "Validasi Sebelum Rename",
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Operasi untuk tag \"${state.tagName}\" dibatalkan sebelum menyentuh file apa pun:",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
        state.reasons.take(5).forEach { reason ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(ErrorContainerDark)
              .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.WarningAmber,
              contentDescription = null,
              tint = ErrorCoral,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = reason,
              style = MaterialTheme.typography.bodySmall,
              color = TextWhite,
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier
          .height(48.dp)
          .testTag("close_renumber_conflict_button"),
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
fun PreserveModePromptDialog(
  onSwitchToSequentialAndPreview: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("preserve_mode_prompt_dialog"),
    title = {
      Text(
        text = "Mode Penomoran: Nomor Tetap",
        style = MaterialTheme.typography.titleLarge,
        color = TextWhite,
      )
    },
    text = {
      Text(
        text = "Dalam mode Nomor Tetap (Preserve Number), menggeser posisi hanya menyimpan urutan tampilan tanpa mengubah nomor file fisik.\n\nIngin beralih ke mode Nomor Berurutan (Sequential Renumber) dan melihat pratinjau penomoran ulang?",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
    },
    confirmButton = {
      Button(
        onClick = onSwitchToSequentialAndPreview,
        modifier = Modifier
          .height(48.dp)
          .testTag("switch_to_sequential_confirm_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        Text(text = "Beralih & Lihat Pratinjau")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.height(48.dp),
      ) {
        Text(text = "Tetap Nomor Tetap", color = TextSecondary)
      }
    },
  )
}

@Composable
fun RenumberWritePermissionDialog(
  state: RenumberFlowState.WritePermissionRequired,
  onChooseFolderAgain: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("renumber_write_permission_dialog"),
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
