package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.TagBackupDuplicatePolicy
import com.example.model.TagBackupFlowState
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
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TagBackupHostDialogs(
  state: TagBackupFlowState,
  onSelectPolicy: (TagBackupDuplicatePolicy) -> Unit,
  onConfirmImport: () -> Unit,
  onDismiss: () -> Unit,
) {
  when (state) {
    TagBackupFlowState.Idle -> Unit
    TagBackupFlowState.Exporting -> {
      TagBackupProgressDialog(
        title = "Mengekspor Tag…",
        subtitle = "Menyimpan seluruh tag ke file JSON melalui SAF.",
      )
    }
    is TagBackupFlowState.ExportCompleted -> {
      TagExportCompletedDialog(
        state = state,
        onDismiss = onDismiss,
      )
    }
    TagBackupFlowState.ValidatingImport -> {
      TagBackupProgressDialog(
        title = "Memeriksa File Backup…",
        subtitle = "Memvalidasi struktur JSON, versi skema, dan memeriksa duplikat.",
      )
    }
    is TagBackupFlowState.ImportPreviewReady -> {
      TagImportPreviewDialog(
        state = state,
        onSelectPolicy = onSelectPolicy,
        onConfirmImport = onConfirmImport,
        onDismiss = onDismiss,
      )
    }
    TagBackupFlowState.Importing -> {
      TagBackupProgressDialog(
        title = "Mengimpor Tag…",
        subtitle = "Menyimpan tag ke database Room dalam satu transaksi.",
      )
    }
    is TagBackupFlowState.ImportCompleted -> {
      TagImportCompletedDialog(
        state = state,
        onDismiss = onDismiss,
      )
    }
    is TagBackupFlowState.Failed -> {
      TagBackupFailedDialog(
        state = state,
        onDismiss = onDismiss,
      )
    }
  }
}

@Composable
private fun TagBackupProgressDialog(
  title: String,
  subtitle: String,
) {
  AlertDialog(
    onDismissRequest = {},
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    title = {
      Text(text = title, style = MaterialTheme.typography.titleLarge, color = TextWhite)
    },
    text = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        CircularProgressIndicator(
          modifier = Modifier.size(32.dp),
          color = GoldenAmber,
          trackColor = NavyBorder,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
      }
    },
    confirmButton = {},
  )
}

@Composable
private fun TagExportCompletedDialog(
  state: TagBackupFlowState.ExportCompleted,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("tag_export_result_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Upload,
          contentDescription = null,
          tint = EmeraldSuccess,
        )
        Text(
          text = "Ekspor Tag Berhasil",
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = EmeraldContainer.copy(alpha = 0.6f),
          border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "${state.tagCount} tag berhasil diekspor",
              style = MaterialTheme.typography.titleSmall,
              color = EmeraldSuccess,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "File: ${state.fileName}",
              style = MaterialTheme.typography.bodySmall,
              color = TextWhite,
            )
          }
        }
        Text(
          text = "Catatan: File ini hanya mencadangkan daftar tag (nama, ID, dan waktu tag), bukan file video, relasi video, atau riwayat rename.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier
          .height(48.dp)
          .testTag("close_tag_export_result_button"),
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
private fun TagImportPreviewDialog(
  state: TagBackupFlowState.ImportPreviewReady,
  onSelectPolicy: (TagBackupDuplicatePolicy) -> Unit,
  onConfirmImport: () -> Unit,
  onDismiss: () -> Unit,
) {
  val preview = state.preview
  val exportedTimeLabel = preview.exportedAtMs?.let { ts ->
    SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(ts))
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("tag_import_preview_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Download,
          contentDescription = null,
          tint = GoldenAmber,
        )
        Text(
          text = "Pratinjau Impor Tag",
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = NavyCard,
          border = BorderStroke(1.dp, NavyBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "File: ${preview.fileName}",
              style = MaterialTheme.typography.labelLarge,
              color = TextWhite,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = buildString {
                append("Skema v${preview.schemaVersion}")
                if (exportedTimeLabel != null) {
                  append(" • Diekspor: $exportedTimeLabel")
                }
              },
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Total dalam file: ${preview.entries.size} tag",
              style = MaterialTheme.typography.bodySmall,
              color = GoldenAmber,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "• Tag baru yang akan ditambahkan: ${preview.newTagCount}",
              style = MaterialTheme.typography.bodySmall,
              color = EmeraldSuccess,
            )
            Text(
              text = "• Nama tag sama (case-insensitive): ${preview.duplicateNameCount}",
              style = MaterialTheme.typography.bodySmall,
              color = if (preview.duplicateNameCount > 0) GoldenAmber else TextSecondary,
            )
            if (preview.idCollisionCount > 0) {
              Text(
                text = "• Tabrakan ID tag baru: ${preview.idCollisionCount} (ID baru aman akan dibuat otomatis)",
                style = MaterialTheme.typography.bodySmall,
                color = ElectricBlueBright,
              )
            }
          }
        }

        if (preview.duplicateNamesSample.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = GoldenAmberContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.5f)),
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
                tint = GoldenAmber,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "Tag yang sudah ada: ${preview.duplicateNamesSample.joinToString(", ")}" +
                  if (preview.duplicateNameCount > preview.duplicateNamesSample.size) {
                    " (+${preview.duplicateNameCount - preview.duplicateNamesSample.size} lainnya)"
                  } else {
                    ""
                  },
                style = MaterialTheme.typography.labelSmall,
                color = TextWhite,
              )
            }
          }
        }

        Text(
          text = "Penanganan tag duplikat:",
          style = MaterialTheme.typography.labelMedium,
          color = TextWhite,
          fontWeight = FontWeight.SemiBold,
        )

        TagBackupDuplicatePolicy.entries.forEach { policy ->
          val selected = state.policy == policy
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable { onSelectPolicy(policy) }
              .testTag("import_policy_${policy.name}"),
            shape = RoundedCornerShape(12.dp),
            color = if (selected) ElectricBlueContainer.copy(alpha = 0.68f) else NavyCard,
            border = BorderStroke(1.dp, if (selected) GoldenAmber else NavyBorder),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.Top,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              RadioButton(
                selected = selected,
                onClick = { onSelectPolicy(policy) },
                colors = RadioButtonDefaults.colors(
                  selectedColor = GoldenAmber,
                  unselectedColor = TextSecondary,
                ),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = policy.title,
                  style = MaterialTheme.typography.labelLarge,
                  color = TextWhite,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = policy.description,
                  style = MaterialTheme.typography.labelSmall,
                  color = TextSecondary,
                )
              }
            }
          }
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = NavyCard,
          border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              imageVector = Icons.Filled.Info,
              contentDescription = null,
              tint = ElectricBlueBright,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "Impor hanya memproses data tag melalui transaksi Room. Relasi video, riwayat rename, dan file fisik Anda tidak akan diubah.",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirmImport,
        modifier = Modifier
          .height(48.dp)
          .testTag("confirm_tag_import_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        Text(text = "Impor Tag", fontWeight = FontWeight.Bold)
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

@Composable
private fun TagImportCompletedDialog(
  state: TagBackupFlowState.ImportCompleted,
  onDismiss: () -> Unit,
) {
  val result = state.result
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("tag_import_result_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.CheckCircle,
          contentDescription = null,
          tint = EmeraldSuccess,
        )
        Text(
          text = "Impor Tag Selesai",
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = NavyCard,
        border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "• Tag baru ditambahkan: ${result.importedNewCount}",
            style = MaterialTheme.typography.bodyMedium,
            color = EmeraldSuccess,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "• Tag yang diperbarui: ${result.updatedExistingCount}",
            style = MaterialTheme.typography.bodySmall,
            color = ElectricBlueBright,
          )
          Text(
            text = "• Tag duplikat dilewati: ${result.skippedDuplicateCount}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
          if (result.regeneratedIdCount > 0) {
            Text(
              text = "• ID baru aman dibuat (tabrakan ID): ${result.regeneratedIdCount}",
              style = MaterialTheme.typography.bodySmall,
              color = GoldenAmber,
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
          .testTag("close_tag_import_result_button"),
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
private fun TagBackupFailedDialog(
  state: TagBackupFlowState.Failed,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("tag_backup_failed_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.ErrorOutline,
          contentDescription = null,
          tint = ErrorCoral,
        )
        Text(
          text = state.title,
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = ErrorContainerDark.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = state.reason,
          style = MaterialTheme.typography.bodyMedium,
          color = TextWhite,
          modifier = Modifier.padding(12.dp),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier
          .height(48.dp)
          .testTag("close_tag_backup_failed_button"),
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
