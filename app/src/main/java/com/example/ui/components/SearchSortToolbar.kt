package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.SortConfig
import com.example.model.SortDirection
import com.example.model.SortField
import com.example.model.ViewMode
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.GoldenAmber
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavySurface
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite

@Composable
fun SearchSortToolbar(
  searchQuery: String,
  onSearchQueryChanged: (String) -> Unit,
  sortConfig: SortConfig,
  onSortFieldSelected: (SortField) -> Unit,
  viewMode: ViewMode,
  onViewModeSelected: (ViewMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  val focusManager = LocalFocusManager.current

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChanged,
        modifier = Modifier
          .weight(1f)
          .testTag("search_video_input"),
        placeholder = {
          Text(
            text = stringResource(R.string.hint_search_videos),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = TextSecondary,
          )
        },
        trailingIcon = {
          if (searchQuery.isNotEmpty()) {
            IconButton(
              onClick = { onSearchQueryChanged("") },
              modifier = Modifier.testTag("clear_search_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Hapus pencarian",
                tint = TextSecondary,
              )
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = NavyCard,
          unfocusedContainerColor = NavyCard,
          focusedBorderColor = ElectricBlue,
          unfocusedBorderColor = NavyBorder,
          cursorColor = GoldenAmber,
        ),
      )

      // Grid / List segmented toggle
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = NavyCard,
        border = BorderStroke(1.dp, NavyBorder),
      ) {
        Row(
          modifier = Modifier.padding(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ViewModeIconButton(
            selected = viewMode == ViewMode.GRID,
            onClick = { onViewModeSelected(ViewMode.GRID) },
            icon = Icons.Filled.GridView,
            contentDescription = "Tampilan Grid",
            testTag = "view_mode_grid_button",
          )
          Spacer(modifier = Modifier.width(2.dp))
          ViewModeIconButton(
            selected = viewMode == ViewMode.LIST,
            onClick = { onViewModeSelected(ViewMode.LIST) },
            icon = Icons.AutoMirrored.Filled.ViewList,
            contentDescription = "Tampilan List",
            testTag = "view_mode_list_button",
          )
        }
      }
    }

    // Sort chips row
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SortField.entries.forEach { field ->
        val isSelected = sortConfig.field == field
        FilterChip(
          selected = isSelected,
          onClick = { onSortFieldSelected(field) },
          modifier = Modifier
            .height(40.dp)
            .testTag("sort_chip_${field.name.lowercase()}"),
          label = {
            Text(
              text = field.label,
              style = MaterialTheme.typography.labelMedium,
            )
          },
          trailingIcon = if (isSelected) {
            {
              Icon(
                imageVector = if (sortConfig.direction == SortDirection.ASCENDING) {
                  Icons.Filled.ArrowUpward
                } else {
                  Icons.Filled.ArrowDownward
                },
                contentDescription = if (sortConfig.direction == SortDirection.ASCENDING) {
                  "Urutan naik"
                } else {
                  "Urutan turun"
                },
                modifier = Modifier.size(16.dp),
              )
            }
          } else {
            null
          },
          shape = RoundedCornerShape(12.dp),
          colors = FilterChipDefaults.filterChipColors(
            containerColor = NavySurface,
            labelColor = TextSecondary,
            selectedContainerColor = ElectricBlueContainer,
            selectedLabelColor = TextWhite,
            selectedTrailingIconColor = GoldenAmber,
          ),
          border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = isSelected,
            borderColor = NavyBorder,
            selectedBorderColor = ElectricBlue,
          ),
        )
      }
    }
  }
}

@Composable
private fun ViewModeIconButton(
  selected: Boolean,
  onClick: () -> Unit,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  testTag: String,
) {
  IconButton(
    onClick = onClick,
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .size(44.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(if (selected) ElectricBlue else NavyCard)
      .testTag(testTag),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = if (selected) TextWhite else TextSecondary,
      modifier = Modifier.size(20.dp),
    )
  }
}
