package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TagMutationResult
import com.example.data.TagValidator
import com.example.model.TagItem
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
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
import kotlinx.coroutines.launch

@Composable
fun CreateOrEditTagDialog(
  initialName: String,
  isEditMode: Boolean,
  onDismiss: () -> Unit,
  onSubmit: suspend (String) -> TagMutationResult,
) {
  var nameInput by remember(initialName) { mutableStateOf(initialName) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()

  val submitAction = {
    if (!isSubmitting) {
      isSubmitting = true
      scope.launch {
        when (val result = onSubmit(nameInput)) {
          is TagMutationResult.Success -> {
            isSubmitting = false
            onDismiss()
          }
          is TagMutationResult.ValidationError -> {
            isSubmitting = false
            errorMessage = result.message
          }
        }
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Label,
          contentDescription = null,
          tint = GoldenAmber,
        )
        Text(
          text = if (isEditMode) "Edit Tag" else "Tambah Tag Baru",
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = if (isEditMode) {
            "Mengubah nama tag hanya memperbarui daftar tag dan tidak mengubah nama file video yang sudah ada."
          } else {
            "Nama tag akan disimpan permanen sebagai referensi penamaan video."
          },
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )

        OutlinedTextField(
          value = nameInput,
          onValueChange = { updated ->
            nameInput = updated
            errorMessage = null
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("tag_name_input"),
          label = { Text("Nama tag") },
          placeholder = { Text("Contoh: Vlog_Liburan") },
          singleLine = true,
          isError = errorMessage != null,
          supportingText = {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Maksimal ${TagValidator.MAX_TAG_LENGTH} karakter aman untuk file",
                color = TextSecondary,
                modifier = Modifier.weight(1f),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "${TagValidator.normalizeInput(nameInput).length}/${TagValidator.MAX_TAG_LENGTH}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
              )
            }
          },
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { submitAction() }),
          shape = RoundedCornerShape(12.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = NavyCard,
            unfocusedContainerColor = NavyCard,
            focusedBorderColor = ElectricBlue,
            unfocusedBorderColor = NavyBorder,
            errorBorderColor = ErrorCoral,
            focusedTextColor = TextWhite,
            unfocusedTextColor = TextWhite,
            focusedLabelColor = ElectricBlueBright,
            unfocusedLabelColor = TextSecondary,
            cursorColor = GoldenAmber,
          ),
        )

        if (errorMessage != null) {
          Text(
            text = errorMessage.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = ErrorCoral,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("tag_name_error"),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = submitAction,
        enabled = !isSubmitting,
        modifier = Modifier
          .height(48.dp)
          .testTag("save_tag_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        Text(text = stringResource(R.string.action_save))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier
          .height(48.dp)
          .testTag("cancel_tag_button"),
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
fun DeleteTagConfirmationDialog(
  tag: TagItem,
  onConfirmDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.DeleteOutline,
          contentDescription = null,
          tint = ErrorCoral,
        )
        Text(
          text = "Hapus Tag \"${tag.name}\"?",
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = ErrorContainerDark.copy(alpha = 0.7f),
          border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.35f)),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "• Tag akan dihapus dari daftar tag.",
              style = MaterialTheme.typography.bodySmall,
              color = TextWhite,
            )
            Text(
              text = "• File video asli Anda TIDAK akan dihapus.",
              style = MaterialTheme.typography.bodySmall,
              color = TextWhite,
            )
            Text(
              text = "• Nama file video yang sudah ada TIDAK akan berubah.",
              style = MaterialTheme.typography.bodySmall,
              color = TextWhite,
            )
          }
        }
        if (tag.assignedVideoCount > 0) {
          Text(
            text = "Saat ini tag ini terhubung ke ${tag.assignedVideoCount} metadata video.",
            style = MaterialTheme.typography.bodySmall,
            color = GoldenAmber,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirmDelete,
        modifier = Modifier
          .height(48.dp)
          .testTag("confirm_delete_tag_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ErrorCoral,
          contentColor = NavyVoid,
        ),
      ) {
        Text(
          text = stringResource(R.string.action_delete),
          fontWeight = FontWeight.Bold,
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier
          .height(48.dp)
          .testTag("cancel_delete_tag_button"),
      ) {
        Text(
          text = stringResource(R.string.action_cancel),
          color = TextSecondary,
        )
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagPickerBottomSheet(
  tags: List<TagItem>,
  initialSelectedTagId: String?,
  targetVideoCount: Int,
  hasAnyExistingTagOnSelection: Boolean,
  onApplyTag: (String) -> Unit,
  onRemoveTagAssignment: () -> Unit,
  onCreateNewTagClick: () -> Unit,
  onDismiss: () -> Unit,
  titleText: String = stringResource(R.string.action_pick_tag),
  subtitleText: String? = null,
  confirmButtonText: String = stringResource(R.string.action_apply_tag),
  allowRemoveTag: Boolean = hasAnyExistingTagOnSelection,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var searchQuery by remember { mutableStateOf("") }
  var selectedTagId by remember(initialSelectedTagId, tags) {
    mutableStateOf(
      initialSelectedTagId?.takeIf { id -> tags.any { it.id == id } }
        ?: tags.firstOrNull()?.id
    )
  }

  val filteredTags = remember(tags, searchQuery) {
    val q = searchQuery.trim()
    if (q.isEmpty()) tags else tags.filter { it.name.contains(q, ignoreCase = true) }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = NavySurface,
    contentColor = TextWhite,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 10.dp)
        .testTag("tag_picker_sheet"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = titleText,
            style = MaterialTheme.typography.titleLarge,
            color = TextWhite,
          )
          Text(
            text = subtitleText ?: "Terapkan ke $targetVideoCount video terpilih (tanpa rename file)",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
        OutlinedButton(
          onClick = onCreateNewTagClick,
          modifier = Modifier
            .height(42.dp)
            .testTag("picker_add_tag_button"),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)),
          contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = null,
            tint = ElectricBlueBright,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "Baru",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricBlueBright,
          )
        }
      }

      if (tags.size > 4) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          modifier = Modifier.fillMaxWidth(),
          placeholder = { Text("Cari tag…", color = TextSecondary) },
          leadingIcon = {
            Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary)
          },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Filled.Close, contentDescription = "Reset", tint = TextSecondary)
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = NavyCard,
            unfocusedContainerColor = NavyCard,
            focusedBorderColor = ElectricBlue,
            unfocusedBorderColor = NavyBorder,
            focusedTextColor = TextWhite,
            unfocusedTextColor = TextWhite,
          ),
        )
      }

      if (tags.isEmpty()) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = NavyCard,
          border = BorderStroke(1.dp, NavyBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = stringResource(R.string.empty_tags_title),
              style = MaterialTheme.typography.titleMedium,
              color = TextWhite,
            )
            Text(
              text = "Buat tag pertama Anda terlebih dahulu untuk menandai video.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 280.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(filteredTags, key = { it.id }) { tag ->
            val isSelected = tag.id == selectedTagId
            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { selectedTagId = tag.id }
                .testTag("picker_tag_item_${tag.id}"),
              shape = RoundedCornerShape(14.dp),
              color = if (isSelected) ElectricBlueContainer else NavyCard,
              border = BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) GoldenAmber else NavyBorder,
              ),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    imageVector = if (isSelected) {
                      Icons.Filled.CheckCircle
                    } else {
                      Icons.Outlined.RadioButtonUnchecked
                    },
                    contentDescription = null,
                    tint = if (isSelected) GoldenAmber else TextSecondary,
                    modifier = Modifier.size(22.dp),
                  )
                  Column {
                    Text(
                      text = tag.name,
                      style = MaterialTheme.typography.titleSmall,
                      color = TextWhite,
                    )
                    Text(
                      text = "${tag.assignedVideoCount} video ditandai",
                      style = MaterialTheme.typography.labelSmall,
                      color = TextSecondary,
                    )
                  }
                }

                if (isSelected) {
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = GoldenAmberContainer,
                  ) {
                    Text(
                      text = "Dipilih",
                      style = MaterialTheme.typography.labelSmall,
                      color = GoldenAmber,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (allowRemoveTag) {
          OutlinedButton(
            onClick = onRemoveTagAssignment,
            modifier = Modifier
              .height(50.dp)
              .testTag("remove_video_tag_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.55f)),
            contentPadding = PaddingValues(horizontal = 14.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.LinkOff,
              contentDescription = null,
              tint = ErrorCoral,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "Lepas Tag", color = ErrorCoral)
          }
        }

        Button(
          onClick = {
            selectedTagId?.let { id -> onApplyTag(id) }
          },
          enabled = selectedTagId != null,
          modifier = Modifier
            .weight(1f)
            .height(50.dp)
            .testTag("confirm_apply_tag_button"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = ElectricBlue,
            contentColor = TextWhite,
          ),
        ) {
          Text(
            text = confirmButtonText,
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
      Spacer(modifier = Modifier.height(4.dp))
    }
  }
}
