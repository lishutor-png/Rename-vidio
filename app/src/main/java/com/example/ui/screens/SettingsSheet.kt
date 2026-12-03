package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.VideoFormatValidator
import com.example.model.FolderInfo
import com.example.model.NumberingMode
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.GoldenAmber
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavySurface
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
  folderInfo: FolderInfo?,
  cacheSizeBytes: Long,
  processedCount: Int,
  numberingMode: NumberingMode = NumberingMode.PRESERVE_NUMBER,
  onSelectNumberingMode: (NumberingMode) -> Unit = {},
  onClearCache: () -> Unit,
  onResetLocalStatus: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = NavySurface,
    contentColor = TextWhite,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Pengaturan Lish Name Vidio",
        style = MaterialTheme.typography.titleLarge,
        color = TextWhite,
      )

      // Phase 4: Two Numbering Modes Selection
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = NavyCard,
        border = BorderStroke(1.dp, NavyBorder),
        modifier = Modifier.testTag("settings_numbering_mode_section"),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "Mode Penomoran Video",
            style = MaterialTheme.typography.titleSmall,
            color = GoldenAmber,
            fontWeight = FontWeight.Bold,
          )

          SettingsNumberingModeRow(
            title = "Nomor Tetap (Preserve Number)",
            description = "Mengubah urutan atau menghapus video tidak mengubah nomor file fisik. Drag & drop hanya mengubah urutan tampilan.",
            selected = numberingMode == NumberingMode.PRESERVE_NUMBER,
            onClick = { onSelectNumberingMode(NumberingMode.PRESERVE_NUMBER) },
            modifier = Modifier.testTag("settings_mode_preserve"),
          )

          SettingsNumberingModeRow(
            title = "Nomor Berurutan (Sequential Renumber)",
            description = "Urutan tampilan menjadi dasar nomor 001, 002, 003… Di menu Rename Massal Anda juga dapat mengatur nomor awal kustom, lebar digit, atau mempertahankan nomor episode asli.",
            selected = numberingMode == NumberingMode.SEQUENTIAL_RENUMBER,
            onClick = { onSelectNumberingMode(NumberingMode.SEQUENTIAL_RENUMBER) },
            modifier = Modifier.testTag("settings_mode_sequential"),
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = EmeraldContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.4f)),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = EmeraldSuccess,
            modifier = Modifier.size(22.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "Akses Penyimpanan SAF Terkontrol",
              style = MaterialTheme.typography.titleSmall,
              color = TextWhite,
            )
            Text(
              text = "Aplikasi mengakses folder melalui Storage Access Framework. Penggantian nama file fisik hanya berjalan setelah Anda menyetujui pratinjau.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = NavyCard,
        border = BorderStroke(1.dp, NavyBorder),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "Folder Terhubung",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
          )
          Text(
            text = folderInfo?.displayName ?: "Belum ada folder aktif",
            style = MaterialTheme.typography.titleSmall,
            color = TextWhite,
          )
          if (folderInfo != null) {
            Text(
              text = folderInfo.treeUriString,
              style = MaterialTheme.typography.labelSmall,
              color = ElectricBlueBright,
              maxLines = 2,
            )
          }
        }
      }

      OutlinedButton(
        onClick = onClearCache,
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("settings_clear_cache_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, NavyBorder),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = NavyCard,
          contentColor = TextWhite,
        ),
      ) {
        Icon(
          imageVector = Icons.Filled.CleaningServices,
          contentDescription = null,
          tint = GoldenAmber,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Bersihkan Cache Thumbnail (${VideoFormatValidator.formatFileSize(cacheSizeBytes)})",
          style = MaterialTheme.typography.labelLarge,
        )
      }

      OutlinedButton(
        onClick = onResetLocalStatus,
        enabled = processedCount > 0,
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("settings_reset_status_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, NavyBorder),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = NavyCard,
          contentColor = TextWhite,
        ),
      ) {
        Icon(
          imageVector = Icons.Filled.RestartAlt,
          contentDescription = null,
          tint = ElectricBlueBright,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Reset Status Lokal ($processedCount)",
          style = MaterialTheme.typography.labelLarge,
        )
      }

      Text(
        text = "Lish Name Vidio • Smart Video Renamer • Phase 5",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
      )
    }
  }
}

@Composable
private fun SettingsNumberingModeRow(
  title: String,
  description: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    color = if (selected) ElectricBlueContainer.copy(alpha = 0.7f) else NavySurface,
    border = BorderStroke(1.dp, if (selected) GoldenAmber.copy(alpha = 0.7f) else NavyBorder),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      RadioButton(
        selected = selected,
        onClick = onClick,
        colors = RadioButtonDefaults.colors(
          selectedColor = GoldenAmber,
          unselectedColor = TextSecondary,
        ),
      )
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = TextWhite,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }
    }
  }
}
