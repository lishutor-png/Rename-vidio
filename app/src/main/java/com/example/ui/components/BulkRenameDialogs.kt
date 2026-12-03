package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RenameNumberingEngine
import com.example.data.TagValidator
import com.example.model.BulkRenameConfig
import com.example.model.BulkRenameFlowState
import com.example.model.IndividualRenameFlowState
import com.example.model.NumberingStyle
import com.example.model.RenameSeparator
import com.example.model.RenumberFlowState
import com.example.model.TagItem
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

@Composable
fun IndividualRenameDialog(
  state: IndividualRenameFlowState.Editing,
  onConfirmRename: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var baseInput by remember(state.video.uriString) { mutableStateOf(state.currentBaseName) }
  val liveValidation = remember(baseInput) { RenameNumberingEngine.validateBaseName(baseInput) }
  val cleanPreview = remember(baseInput, state.extensionWithDot) {
    val norm = TagValidator.normalizeInput(baseInput)
    if (norm.isNotBlank()) "$norm${state.extensionWithDot}" else ""
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("individual_rename_dialog"),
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
          text = stringResource(R.string.individual_rename_title),
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = NavyCard,
          border = BorderStroke(1.dp, NavyBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = "Nama file saat ini:",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
            Text(
              text = state.video.name,
              style = MaterialTheme.typography.bodyMedium,
              color = TextWhite,
              fontWeight = FontWeight.SemiBold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = baseInput,
            onValueChange = { baseInput = it },
            enabled = !state.isSubmitting,
            singleLine = true,
            label = { Text("Nama baru (tanpa ekstensi)") },
            modifier = Modifier
              .weight(1f)
              .testTag("individual_rename_input"),
            shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextWhite),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = NavyCard,
              unfocusedContainerColor = NavyCard,
              focusedBorderColor = ElectricBlueBright,
              unfocusedBorderColor = NavyBorder,
              cursorColor = GoldenAmber,
            ),
          )

          if (state.extensionWithDot.isNotEmpty()) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = ElectricBlueContainer,
              border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.5f)),
            ) {
              Text(
                text = state.extensionWithDot,
                style = MaterialTheme.typography.labelLarge,
                color = GoldenAmber,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
              )
            }
          }
        }

        if (cleanPreview.isNotEmpty()) {
          Text(
            text = "Hasil: $cleanPreview",
            style = MaterialTheme.typography.labelMedium,
            color = EmeraldSuccess,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        val displayedError = state.errorMessage ?: liveValidation
        if (displayedError != null) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = ErrorContainerDark,
            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = displayedError,
              style = MaterialTheme.typography.bodySmall,
              color = ErrorCoral,
              modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("individual_rename_error"),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmRename(baseInput) },
        enabled = !state.isSubmitting && liveValidation == null && cleanPreview != state.video.name,
        modifier = Modifier
          .height(48.dp)
          .testTag("confirm_individual_rename_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        if (state.isSubmitting) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = TextWhite,
            strokeWidth = 2.dp,
          )
          Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
          text = if (state.isSubmitting) "Menyimpan…" else "Simpan Nama",
          fontWeight = FontWeight.Bold,
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !state.isSubmitting,
        modifier = Modifier.height(48.dp),
      ) {
        Text(text = stringResource(R.string.action_cancel), color = TextSecondary)
      }
    },
  )
}

@Composable
fun BulkRenameConfigDialog(
  state: BulkRenameFlowState.Configuring,
  allTags: List<TagItem>,
  onSelectSourceTag: (String?) -> Unit,
  onUpdateConfig: ((BulkRenameConfig) -> BulkRenameConfig) -> Unit,
  onProceedPreview: () -> Unit,
  onDismiss: () -> Unit,
) {
  val config = state.config
  val cleanPrefix = TagValidator.normalizeInput(config.basePrefix).ifBlank { "Video" }
  val sampleNumber = when (config.numberingStyle) {
    NumberingStyle.SEQUENTIAL_FROM_START -> config.startNumber.coerceAtLeast(1)
    NumberingStyle.KEEP_ORIGINAL_EPISODE -> config.episodeDrafts.firstOrNull()?.manualNumberInput?.toIntOrNull()
      ?: config.episodeDrafts.firstOrNull()?.detectedEpisodeNumber
      ?: 23
    NumberingStyle.PRESERVE_SAFE_NUMBER -> 1
  }
  val sampleExt = config.targetVideos.firstOrNull()?.name?.let {
    RenameNumberingEngine.extractOriginalExtensionWithDot(it)
  }.orEmpty().ifBlank { ".mp4" }
  val sampleName = RenameNumberingEngine.buildTargetFileName(
    tagName = cleanPrefix,
    sequenceNumber = sampleNumber.coerceAtLeast(1),
    originalFileName = "sample$sampleExt",
    separator = config.separator,
    digitWidth = config.digitWidth,
  )

  var startNumInput by remember(config.sourceTagId, config.targetVideos.size) {
    mutableStateOf(config.startNumber.toString())
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("bulk_rename_config_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.DriveFileRenameOutline,
          contentDescription = null,
          tint = GoldenAmber,
        )
        Text(
          text = stringResource(R.string.bulk_rename_title),
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 430.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Group source selector
        if (allTags.isNotEmpty()) {
          Text(
            text = "Pilih Kelompok/Tag (${config.targetVideos.size} video dipilih):",
            style = MaterialTheme.typography.labelMedium,
            color = TextWhite,
            fontWeight = FontWeight.SemiBold,
          )
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            items(allTags, key = { it.id }) { tag ->
              val selected = config.sourceTagId == tag.id
              FilterChip(
                selected = selected,
                onClick = { onSelectSourceTag(tag.id) },
                modifier = Modifier.testTag("bulk_source_tag_${tag.id}"),
                label = {
                  Text(
                    text = "${tag.name} (${tag.assignedVideoCount})",
                    style = MaterialTheme.typography.labelSmall,
                  )
                },
                leadingIcon = {
                  Icon(
                    imageVector = if (selected) Icons.Filled.SelectAll else Icons.Filled.Label,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                  )
                },
                colors = FilterChipDefaults.filterChipColors(
                  containerColor = NavyCard,
                  labelColor = TextSecondary,
                  iconColor = ElectricBlueBright,
                  selectedContainerColor = GoldenAmberContainer,
                  selectedLabelColor = GoldenAmber,
                  selectedLeadingIconColor = GoldenAmber,
                ),
                border = FilterChipDefaults.filterChipBorder(
                  enabled = true,
                  selected = selected,
                  borderColor = NavyBorder,
                  selectedBorderColor = GoldenAmber,
                ),
              )
            }
          }
        } else {
          Text(
            text = "${config.targetVideos.size} video terpilih untuk di-rename massal.",
            style = MaterialTheme.typography.labelMedium,
            color = GoldenAmber,
          )
        }

        // Base name / Prefix
        OutlinedTextField(
          value = config.basePrefix,
          onValueChange = { next -> onUpdateConfig { it.copy(basePrefix = next) } },
          singleLine = true,
          label = { Text("Nama dasar / prefix") },
          placeholder = { Text("Contoh: Tutorial Photoshop") },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("bulk_prefix_input"),
          shape = RoundedCornerShape(12.dp),
          textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextWhite),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = NavyCard,
            unfocusedContainerColor = NavyCard,
            focusedBorderColor = ElectricBlueBright,
            unfocusedBorderColor = NavyBorder,
            cursorColor = GoldenAmber,
          ),
        )

        // Separator choices
        Text(
          text = "Pemisah nama:",
          style = MaterialTheme.typography.labelMedium,
          color = TextWhite,
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          RenameSeparator.entries.forEach { sep ->
            val selected = config.separator == sep
            FilterChip(
              selected = selected,
              onClick = { onUpdateConfig { it.copy(separator = sep) } },
              modifier = Modifier.testTag("bulk_separator_${sep.name}"),
              label = { Text(sep.label, style = MaterialTheme.typography.labelSmall) },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = NavyCard,
                labelColor = TextSecondary,
                selectedContainerColor = ElectricBlueContainer,
                selectedLabelColor = ElectricBlueBright,
              ),
              border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = NavyBorder,
                selectedBorderColor = ElectricBlueBright,
              ),
            )
          }
        }

        // 3 Flexible Numbering Styles
        Text(
          text = "Opsi Penomoran:",
          style = MaterialTheme.typography.labelMedium,
          color = TextWhite,
          fontWeight = FontWeight.SemiBold,
        )

        NumberingStyle.entries.forEach { style ->
          val selected = config.numberingStyle == style
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable { onUpdateConfig { it.copy(numberingStyle = style) } }
              .testTag("bulk_numbering_style_${style.name}"),
            shape = RoundedCornerShape(12.dp),
            color = if (selected) ElectricBlueContainer.copy(alpha = 0.65f) else NavyCard,
            border = BorderStroke(1.dp, if (selected) GoldenAmber else NavyBorder),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                RadioButton(
                  selected = selected,
                  onClick = { onUpdateConfig { it.copy(numberingStyle = style) } },
                  colors = RadioButtonDefaults.colors(
                    selectedColor = GoldenAmber,
                    unselectedColor = TextSecondary,
                  ),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = style.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextWhite,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text = style.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                  )
                }
              }

              // Option A: Start number + digit width
              if (selected && style == NumberingStyle.SEQUENTIAL_FROM_START) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  OutlinedTextField(
                    value = startNumInput,
                    onValueChange = { text ->
                      val digitsOnly = text.filter(Char::isDigit).take(5)
                      startNumInput = digitsOnly
                      val parsed = digitsOnly.toIntOrNull()?.coerceAtLeast(1) ?: 1
                      onUpdateConfig { it.copy(startNumber = parsed) }
                    },
                    singleLine = true,
                    label = { Text("Mulai dari") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                      .width(110.dp)
                      .testTag("bulk_start_number_input"),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextWhite),
                    colors = OutlinedTextFieldDefaults.colors(
                      focusedContainerColor = NavySurface,
                      unfocusedContainerColor = NavySurface,
                      focusedBorderColor = GoldenAmber,
                      unfocusedBorderColor = NavyBorder,
                    ),
                  )

                  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                      text = "Lebar digit:",
                      style = MaterialTheme.typography.labelSmall,
                      color = TextSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      listOf(2, 3, 4).forEach { width ->
                        val widthSelected = config.digitWidth == width
                        FilterChip(
                          selected = widthSelected,
                          onClick = { onUpdateConfig { it.copy(digitWidth = width) } },
                          modifier = Modifier.testTag("bulk_digit_width_$width"),
                          label = { Text("${width}d", style = MaterialTheme.typography.labelSmall) },
                          colors = FilterChipDefaults.filterChipColors(
                            containerColor = NavySurface,
                            labelColor = TextSecondary,
                            selectedContainerColor = GoldenAmberContainer,
                            selectedLabelColor = GoldenAmber,
                          ),
                        )
                      }
                    }
                  }
                }
              }

              // Option B: Inspect & manually fix original episode numbers
              if (selected && style == NumberingStyle.KEEP_ORIGINAL_EPISODE) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = "Lebar digit:",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                  )
                  listOf(2, 3, 4).forEach { width ->
                    val widthSelected = config.digitWidth == width
                    FilterChip(
                      selected = widthSelected,
                      onClick = { onUpdateConfig { it.copy(digitWidth = width) } },
                      label = { Text("${width}d", style = MaterialTheme.typography.labelSmall) },
                      colors = FilterChipDefaults.filterChipColors(
                        containerColor = NavySurface,
                        labelColor = TextSecondary,
                        selectedContainerColor = GoldenAmberContainer,
                        selectedLabelColor = GoldenAmber,
                      ),
                    )
                  }
                }

                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(NavySurface)
                    .padding(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  config.episodeDrafts.forEach { draft ->
                    val parsedNum = draft.manualNumberInput.trim().toIntOrNull()
                    val isUnidentified = parsedNum == null || parsedNum < 1
                    val needsAmbiguousCheck = !isUnidentified && draft.isAmbiguous && !draft.isManuallyConfirmed
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = draft.video.name,
                          style = MaterialTheme.typography.labelMedium,
                          color = TextWhite,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text = when {
                            isUnidentified -> draft.inspectionNote ?: "Belum teridentifikasi — isi angka manual"
                            needsAmbiguousCheck -> draft.inspectionNote ?: "Ambigu — periksa lalu konfirmasi atau ubah"
                            draft.detectedEpisodeNumber != null && parsedNum == draft.detectedEpisodeNumber ->
                              "Nomor episode: ${RenameNumberingEngine.formatSequenceNumber(parsedNum!!, config.digitWidth)}"
                            else ->
                              "Nomor manual: ${RenameNumberingEngine.formatSequenceNumber(parsedNum!!, config.digitWidth)}"
                          },
                          style = MaterialTheme.typography.labelSmall,
                          color = if (isUnidentified || needsAmbiguousCheck) GoldenAmber else EmeraldSuccess,
                        )
                      }
                      if (needsAmbiguousCheck) {
                        TextButton(
                          onClick = {
                            onUpdateConfig { cfg ->
                              cfg.copy(
                                episodeDrafts = cfg.episodeDrafts.map { entry ->
                                  if (entry.video.uriString == draft.video.uriString) {
                                    entry.copy(isManuallyConfirmed = true)
                                  } else {
                                    entry
                                  }
                                }
                              )
                            }
                          },
                          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                          modifier = Modifier.testTag("confirm_ambiguous_${draft.video.documentId}"),
                        ) {
                          Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Konfirmasi nomor episode ${draft.video.name}",
                            tint = GoldenAmber,
                            modifier = Modifier.size(16.dp),
                          )
                          Spacer(modifier = Modifier.width(2.dp))
                          Text("Sesuai", style = MaterialTheme.typography.labelSmall, color = GoldenAmber)
                        }
                      }
                      OutlinedTextField(
                        value = draft.manualNumberInput,
                        onValueChange = { input ->
                          val clean = input.filter(Char::isDigit).take(5)
                          onUpdateConfig { cfg ->
                            cfg.copy(
                              episodeDrafts = cfg.episodeDrafts.map { entry ->
                                if (entry.video.uriString == draft.video.uriString) {
                                  entry.copy(
                                    manualNumberInput = clean,
                                    isManuallyConfirmed = true,
                                  )
                                } else {
                                  entry
                                }
                              }
                            )
                          }
                        },
                        singleLine = true,
                        placeholder = { Text("?") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                          .width(74.dp)
                          .testTag("episode_input_${draft.video.documentId}"),
                        shape = RoundedCornerShape(8.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = TextWhite),
                        colors = OutlinedTextFieldDefaults.colors(
                          focusedContainerColor = NavyCard,
                          unfocusedContainerColor = NavyCard,
                          focusedBorderColor = if (isUnidentified || needsAmbiguousCheck) GoldenAmber else EmeraldSuccess,
                          unfocusedBorderColor = if (isUnidentified || needsAmbiguousCheck) GoldenAmber.copy(alpha = 0.7f) else NavyBorder,
                        ),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Live example chip
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = EmeraldContainer.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "Contoh hasil: $sampleName",
            style = MaterialTheme.typography.labelMedium,
            color = TextWhite,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (state.validationError != null) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = ErrorContainerDark,
            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = ErrorCoral,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = state.validationError,
                style = MaterialTheme.typography.bodySmall,
                color = ErrorCoral,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onProceedPreview,
        modifier = Modifier
          .height(48.dp)
          .testTag("bulk_rename_preview_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        Text(
          text = "Lihat Pratinjau (${config.targetVideos.size})",
          fontWeight = FontWeight.Bold,
        )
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
fun BulkRenameHostDialogs(
  state: BulkRenameFlowState,
  allTags: List<TagItem>,
  onSelectSourceTag: (String?) -> Unit,
  onUpdateConfig: ((BulkRenameConfig) -> BulkRenameConfig) -> Unit,
  onPreparePreview: () -> Unit,
  onBackToConfig: () -> Unit,
  onConfirmApply: () -> Unit,
  onChooseFolderAgain: () -> Unit,
  onDismiss: () -> Unit,
) {
  when (state) {
    BulkRenameFlowState.Idle -> Unit
    is BulkRenameFlowState.Configuring -> {
      BulkRenameConfigDialog(
        state = state,
        allTags = allTags,
        onSelectSourceTag = onSelectSourceTag,
        onUpdateConfig = onUpdateConfig,
        onProceedPreview = onPreparePreview,
        onDismiss = onDismiss,
      )
    }
    is BulkRenameFlowState.PreparingPreview -> {
      RenumberPreparingDialog(
        state = RenumberFlowState.PreparingPreview(
          tag = TagItem(id = "", name = state.title, createdAtMs = 0L, updatedAtMs = 0L),
          totalCount = state.totalCount,
        ),
        onDismiss = onDismiss,
      )
    }
    is BulkRenameFlowState.PreviewReady -> {
      RenumberPreviewDialog(
        state = RenumberFlowState.PreviewReady(
          tag = state.syntheticTag,
          items = state.items,
          changedCount = state.changedCount,
        ),
        onBackToEditor = onBackToConfig,
        onCancelFlow = onDismiss,
        onConfirmApply = onConfirmApply,
      )
    }
    is BulkRenameFlowState.Running -> {
      RenumberProgressDialog(
        state = RenumberFlowState.Running(
          tag = TagItem(id = "", name = state.title, createdAtMs = 0L, updatedAtMs = 0L),
          stageLabel = state.stageLabel,
          currentIndex = state.currentIndex,
          totalCount = state.totalCount,
          currentFileName = state.currentFileName,
        ),
      )
    }
    is BulkRenameFlowState.Completed -> {
      RenumberResultDialog(
        state = state.outcome,
        onDismiss = onDismiss,
      )
    }
    is BulkRenameFlowState.ConflictDetected -> {
      RenumberConflictDialog(
        state = RenumberFlowState.ConflictDetected(
          tagName = state.title,
          reasons = state.reasons,
        ),
        onDismiss = onDismiss,
      )
    }
    is BulkRenameFlowState.WritePermissionRequired -> {
      RenumberWritePermissionDialog(
        state = RenumberFlowState.WritePermissionRequired(
          folderDisplayName = state.folderDisplayName,
          reason = state.reason,
        ),
        onChooseFolderAgain = onChooseFolderAgain,
        onDismiss = onDismiss,
      )
    }
  }
}

@Composable
fun IndividualRenameWritePermissionDialog(
  state: IndividualRenameFlowState.WritePermissionRequired,
  onChooseFolderAgain: () -> Unit,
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
