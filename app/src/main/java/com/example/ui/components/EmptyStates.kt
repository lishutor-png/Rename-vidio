package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GoldenAmber
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite

@Composable
fun NoFolderEmptyState(
  onPickFolder: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .widthIn(max = 520.dp)
      .testTag("empty_no_folder_state"),
    shape = RoundedCornerShape(24.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, NavyBorder),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_empty_folder_hero_1796048273705),
        contentDescription = "Ilustrasi pilih folder video",
        modifier = Modifier
          .fillMaxWidth()
          .height(176.dp)
          .clip(RoundedCornerShape(16.dp)),
        contentScale = ContentScale.Crop,
      )

      Text(
        text = stringResource(R.string.empty_no_folder_title),
        style = MaterialTheme.typography.titleLarge,
        color = TextWhite,
        textAlign = TextAlign.Center,
      )

      Text(
        text = stringResource(R.string.empty_no_folder_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )

      Button(
        onClick = onPickFolder,
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .testTag("empty_pick_folder_button"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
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
    }
  }
}

@Composable
fun ScanningStateCard(
  discoveredCount: Int,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("scanning_state_card"),
    shape = RoundedCornerShape(20.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
  ) {
    Column(
      modifier = Modifier.padding(28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      CircularProgressIndicator(
        color = GoldenAmber,
        trackColor = NavyBorder,
        modifier = Modifier.size(44.dp),
      )
      Text(
        text = "Memindai Folder Video…",
        style = MaterialTheme.typography.titleMedium,
        color = TextWhite,
      )
      Text(
        text = if (discoveredCount > 0) {
          "$discoveredCount video ditemukan sejauh ini"
        } else {
          "Membaca daftar file video yang didukung"
        },
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
fun EmptyVideosStateCard(
  onChangeFolder: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("empty_videos_state"),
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
        imageVector = Icons.Filled.FolderOff,
        contentDescription = null,
        tint = GoldenAmber,
        modifier = Modifier.size(48.dp),
      )
      Text(
        text = stringResource(R.string.empty_no_videos_title),
        style = MaterialTheme.typography.titleMedium,
        color = TextWhite,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.empty_no_videos_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )
      Button(
        onClick = onChangeFolder,
        modifier = Modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        Text(text = stringResource(R.string.action_change_folder))
      }
    }
  }
}

@Composable
fun EmptySearchStateCard(
  searchQuery: String,
  onClearSearch: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("empty_search_state"),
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
        imageVector = Icons.Filled.SearchOff,
        contentDescription = null,
        tint = ElectricBlueBright,
        modifier = Modifier.size(44.dp),
      )
      Text(
        text = stringResource(R.string.empty_search_title),
        style = MaterialTheme.typography.titleMedium,
        color = TextWhite,
      )
      Text(
        text = "\"$searchQuery\" — ${stringResource(R.string.empty_search_desc)}",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )
      OutlinedButton(
        onClick = onClearSearch,
        modifier = Modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, NavyBorder),
      ) {
        Text(text = "Reset Pencarian", color = TextWhite)
      }
    }
  }
}

@Composable
fun ScanErrorStateCard(
  message: String,
  onPickFolder: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("scan_error_state"),
    shape = RoundedCornerShape(20.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.5f)),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.WarningAmber,
        contentDescription = null,
        tint = ErrorCoral,
        modifier = Modifier.size(44.dp),
      )
      Text(
        text = "Gagal Membaca Folder",
        style = MaterialTheme.typography.titleMedium,
        color = TextWhite,
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )
      Button(
        onClick = onPickFolder,
        modifier = Modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        Text(text = stringResource(R.string.action_choose_folder))
      }
    }
  }
}
