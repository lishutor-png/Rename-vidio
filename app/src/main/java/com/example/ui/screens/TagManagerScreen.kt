package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TagMutationResult
import com.example.model.TagBackupDuplicatePolicy
import com.example.model.TagItem
import com.example.model.VideoTagAssignment
import com.example.ui.MainUiState
import com.example.ui.components.CreateOrEditTagDialog
import com.example.ui.components.DeleteTagConfirmationDialog
import com.example.ui.components.TagBackupHostDialogs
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TagManagerScreen(
  uiState: MainUiState,
  onTagSearchQueryChanged: (String) -> Unit,
  onSelectTag: (TagItem) -> Unit,
  onCreateTag: suspend (String) -> TagMutationResult,
  onRenameTag: suspend (String, String) -> TagMutationResult,
  onDeleteTag: (String) -> Unit,
  onClearInspectionAssignment: (String) -> Unit,
  onUseTagOnVideos: (TagItem) -> Unit,
  onDismissBanner: () -> Unit,
  modifier: Modifier = Modifier,
  onExportTagsClick: () -> Unit = {},
  onImportTagsClick: () -> Unit = {},
  onSelectTagImportPolicy: (TagBackupDuplicatePolicy) -> Unit = {},
  onConfirmTagImport: () -> Unit = {},
  onDismissTagBackupFlow: () -> Unit = {},
) {
  var showCreateDialog by remember { mutableStateOf(false) }
  var editingTag by remember { mutableStateOf<TagItem?>(null) }
  var deletingTag by remember { mutableStateOf<TagItem?>(null) }
  var showInspectionList by remember { mutableStateOf(false) }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(NavyVoid),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 1040.dp)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.nav_tag_manager),
            style = MaterialTheme.typography.headlineMedium,
            color = TextWhite,
          )
          Text(
            text = "${uiState.allTags.size} tag tersimpan permanen",
            style = MaterialTheme.typography.bodySmall,
            color = GoldenAmber,
          )
        }

        Button(
          onClick = { showCreateDialog = true },
          modifier = Modifier
            .height(48.dp)
            .testTag("add_tag_button"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = ElectricBlue,
            contentColor = TextWhite,
          ),
          contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.action_add_tag),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }

      if (uiState.bannerMessage != null) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          color = ElectricBlueContainer,
          border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.4f)),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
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

      // Search Input
      OutlinedTextField(
        value = uiState.tagSearchQuery,
        onValueChange = onTagSearchQueryChanged,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("tag_search_input"),
        placeholder = {
          Text(
            text = stringResource(R.string.hint_search_tags),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        },
        leadingIcon = {
          Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary)
        },
        trailingIcon = {
          if (uiState.tagSearchQuery.isNotEmpty()) {
            IconButton(
              onClick = { onTagSearchQueryChanged("") },
              modifier = Modifier.testTag("clear_tag_search_button"),
            ) {
              Icon(Icons.Filled.Close, contentDescription = "Reset pencarian", tint = TextSecondary)
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = NavyCard,
          unfocusedContainerColor = NavyCard,
          focusedBorderColor = ElectricBlue,
          unfocusedBorderColor = NavyBorder,
          cursorColor = GoldenAmber,
        ),
      )

      // Backup Tag Menu (JSON Export / Import via SAF)
      TagBackupMenuCard(
        tagCount = uiState.allTags.size,
        onExportClick = onExportTagsClick,
        onImportClick = onImportTagsClick,
      )

      // Missing files inspection warning if any assigned video disappeared from its folder
      if (uiState.inspectedMissingAssignments.isNotEmpty()) {
        MissingMetadataInspectionCard(
          missingAssignments = uiState.inspectedMissingAssignments,
          allTags = uiState.allTags,
          expanded = showInspectionList,
          onToggleExpanded = { showInspectionList = !showInspectionList },
          onRemoveStaleAssignment = onClearInspectionAssignment,
        )
      }

      // Content area
      when {
        uiState.allTags.isEmpty() -> {
          EmptyTagsStateCard(
            onCreateTag = { showCreateDialog = true },
            modifier = Modifier.padding(top = 16.dp),
          )
        }
        uiState.filteredTags.isEmpty() -> {
          EmptyTagSearchCard(
            query = uiState.tagSearchQuery,
            onClearSearch = { onTagSearchQueryChanged("") },
            modifier = Modifier.padding(top = 16.dp),
          )
        }
        else -> {
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .testTag("tag_list"),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(uiState.filteredTags, key = { it.id }) { tag ->
              TagCard(
                tag = tag,
                isSelected = tag.id == uiState.activeTagId,
                onSelectClick = { onSelectTag(tag) },
                onUseClick = { onUseTagOnVideos(tag) },
                onEditClick = { editingTag = tag },
                onDeleteClick = { deletingTag = tag },
              )
            }
          }
        }
      }
    }
  }

  if (showCreateDialog) {
    CreateOrEditTagDialog(
      initialName = "",
      isEditMode = false,
      onDismiss = { showCreateDialog = false },
      onSubmit = { rawName -> onCreateTag(rawName) },
    )
  }

  editingTag?.let { target ->
    CreateOrEditTagDialog(
      initialName = target.name,
      isEditMode = true,
      onDismiss = { editingTag = null },
      onSubmit = { rawName -> onRenameTag(target.id, rawName) },
    )
  }

  deletingTag?.let { target ->
    DeleteTagConfirmationDialog(
      tag = target,
      onConfirmDelete = {
        onDeleteTag(target.id)
        deletingTag = null
      },
      onDismiss = { deletingTag = null },
    )
  }

  TagBackupHostDialogs(
    state = uiState.tagBackupFlowState,
    onSelectPolicy = onSelectTagImportPolicy,
    onConfirmImport = onConfirmTagImport,
    onDismiss = onDismissTagBackupFlow,
  )
}

@Composable
private fun TagBackupMenuCard(
  tagCount: Int,
  onExportClick: () -> Unit,
  onImportClick: () -> Unit,
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("tag_backup_menu_card"),
    shape = RoundedCornerShape(16.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, NavyBorder),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.tag_backup_title),
            style = MaterialTheme.typography.titleSmall,
            color = TextWhite,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Ekspor atau impor daftar tag saja (tidak mencadangkan video atau riwayat rename).",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onExportClick,
          enabled = tagCount > 0,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("export_tags_button"),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(
            1.dp,
            if (tagCount > 0) ElectricBlueBright.copy(alpha = 0.65f) else NavyBorder,
          ),
          contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Upload,
            contentDescription = null,
            tint = if (tagCount > 0) ElectricBlueBright else TextSecondary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.action_export_tags),
            style = MaterialTheme.typography.labelLarge,
            color = if (tagCount > 0) ElectricBlueBright else TextSecondary,
          )
        }

        OutlinedButton(
          onClick = onImportClick,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("import_tags_button"),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.65f)),
          contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Download,
            contentDescription = null,
            tint = GoldenAmber,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.action_import_tags),
            style = MaterialTheme.typography.labelLarge,
            color = GoldenAmber,
          )
        }
      }
    }
  }
}

@Composable
private fun TagCard(
  tag: TagItem,
  isSelected: Boolean,
  onSelectClick: () -> Unit,
  onUseClick: () -> Unit,
  onEditClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID")) }
  val createdText = remember(tag.createdAtMs) { dateFormatter.format(Date(tag.createdAtMs)) }
  val updatedText = remember(tag.updatedAtMs) { dateFormatter.format(Date(tag.updatedAtMs)) }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .clickable(onClick = onSelectClick)
      .testTag("tag_card_${tag.id}"),
    shape = RoundedCornerShape(18.dp),
    color = if (isSelected) ElectricBlueContainer.copy(alpha = 0.72f) else NavyCard,
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) GoldenAmber else NavyBorder,
    ),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier = Modifier
              .size(40.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(if (isSelected) GoldenAmberContainer else NavyCardElevated),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.Label,
              contentDescription = null,
              tint = if (isSelected) GoldenAmber else ElectricBlueBright,
              modifier = Modifier.size(22.dp),
            )
          }

          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = tag.name,
                style = MaterialTheme.typography.titleMedium,
                color = TextWhite,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (isSelected) {
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = GoldenAmberContainer,
                  border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.5f)),
                ) {
                  Text(
                    text = "Dipilih",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldenAmber,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
              }
            }

            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${tag.assignedVideoCount} video",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricBlueBright,
              )
              if (tag.needsInspectionCount > 0) {
                Text(
                  text = "• ${tag.needsInspectionCount} perlu diperiksa",
                  style = MaterialTheme.typography.labelSmall,
                  color = GoldenAmber,
                )
              }
            }
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          IconButton(
            onClick = onEditClick,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(10.dp))
              .background(NavySurface)
              .testTag("edit_tag_button_${tag.id}"),
          ) {
            Icon(
              imageVector = Icons.Filled.Edit,
              contentDescription = "Edit tag ${tag.name}",
              tint = ElectricBlueBright,
              modifier = Modifier.size(19.dp),
            )
          }

          IconButton(
            onClick = onDeleteClick,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(10.dp))
              .background(NavySurface)
              .testTag("delete_tag_button_${tag.id}"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = "Hapus tag ${tag.name}",
              tint = com.example.ui.theme.ErrorCoral,
              modifier = Modifier.size(19.dp),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text(
            text = "Dibuat: $createdText",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
          Text(
            text = "Diperbarui: $updatedText",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }

        OutlinedButton(
          onClick = onUseClick,
          modifier = Modifier
            .height(40.dp)
            .testTag("use_tag_button_${tag.id}"),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.55f)),
          contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
          Text(
            text = "Gunakan",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricBlueBright,
          )
        }
      }
    }
  }
}

@Composable
private fun MissingMetadataInspectionCard(
  missingAssignments: List<VideoTagAssignment>,
  allTags: List<TagItem>,
  expanded: Boolean,
  onToggleExpanded: () -> Unit,
  onRemoveStaleAssignment: (String) -> Unit,
) {
  val tagNames = remember(allTags) { allTags.associate { it.id to it.name } }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("inspection_warning_card"),
    shape = RoundedCornerShape(16.dp),
    color = GoldenAmberContainer.copy(alpha = 0.55f),
    border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.45f)),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.WarningAmber,
            contentDescription = null,
            tint = GoldenAmber,
          )
          Text(
            text = "${missingAssignments.size} metadata video perlu diperiksa (file tidak ditemukan saat pindai terakhir)",
            style = MaterialTheme.typography.bodySmall,
            color = TextWhite,
          )
        }
        TextButton(onClick = onToggleExpanded) {
          Text(
            text = if (expanded) "Tutup" else "Lihat",
            color = GoldenAmber,
          )
        }
      }

      if (expanded) {
        missingAssignments.take(5).forEach { assignment ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(NavyCard)
              .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = assignment.lastKnownFileName,
                style = MaterialTheme.typography.bodySmall,
                color = TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "Tag: ${tagNames[assignment.tagId] ?: "Tag"} • Status: Perlu diperiksa",
                style = MaterialTheme.typography.labelSmall,
                color = GoldenAmber,
              )
            }
            TextButton(onClick = { onRemoveStaleAssignment(assignment.videoUriString) }) {
              Text(text = "Hapus Catatan", color = TextSecondary)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyTagsStateCard(
  onCreateTag: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("empty_tags_state"),
    shape = RoundedCornerShape(20.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, NavyBorder),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(56.dp)
          .clip(RoundedCornerShape(16.dp))
          .background(EmeraldContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Label,
          contentDescription = null,
          tint = EmeraldSuccess,
          modifier = Modifier.size(30.dp),
        )
      }
      Text(
        text = stringResource(R.string.empty_tags_title),
        style = MaterialTheme.typography.titleMedium,
        color = TextWhite,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.empty_tags_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )
      Button(
        onClick = onCreateTag,
        modifier = Modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = stringResource(R.string.action_add_tag))
      }
    }
  }
}

@Composable
private fun EmptyTagSearchCard(
  query: String,
  onClearSearch: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("empty_tag_search_state"),
    shape = RoundedCornerShape(20.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, NavyBorder),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.SearchOff,
        contentDescription = null,
        tint = ElectricBlueBright,
        modifier = Modifier.size(40.dp),
      )
      Text(
        text = "Tag \"$query\" tidak ditemukan",
        style = MaterialTheme.typography.titleMedium,
        color = TextWhite,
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
