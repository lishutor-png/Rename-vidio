package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.FolderInfo
import com.example.model.NumberingMode
import com.example.model.SortConfig
import com.example.model.SortDirection
import com.example.model.SortField
import com.example.model.ViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lishPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "lish_name_vidio_prefs"
)

data class AppPreferences(
  val lastFolder: FolderInfo? = null,
  val viewMode: ViewMode = ViewMode.LIST,
  val sortConfig: SortConfig = SortConfig(SortField.NAME, SortDirection.ASCENDING),
  val processedUris: Set<String> = emptySet(),
  val numberingMode: NumberingMode = NumberingMode.PRESERVE_NUMBER,
)

interface PreferencesStore {
  val preferencesFlow: Flow<AppPreferences>
  suspend fun saveLastFolder(treeUriString: String, displayName: String)
  suspend fun clearLastFolder()
  suspend fun saveViewMode(viewMode: ViewMode)
  suspend fun saveSortConfig(sortConfig: SortConfig)
  suspend fun saveNumberingMode(numberingMode: NumberingMode)
  suspend fun toggleProcessedUri(uriString: String)
  suspend fun migrateProcessedUri(oldUriString: String, newUriString: String, markNewProcessed: Boolean = true)
  suspend fun removeProcessedUris(uriStrings: Set<String>) {}
  suspend fun clearProcessedUris()
}

class DataStorePreferencesRepository(
  private val context: Context,
) : PreferencesStore {

  private object Keys {
    val LAST_FOLDER_URI = stringPreferencesKey("last_folder_uri")
    val LAST_FOLDER_NAME = stringPreferencesKey("last_folder_name")
    val VIEW_MODE = stringPreferencesKey("view_mode")
    val SORT_FIELD = stringPreferencesKey("sort_field")
    val SORT_DIRECTION = stringPreferencesKey("sort_direction")
    val PROCESSED_URIS = stringSetPreferencesKey("processed_uris_local")
    val NUMBERING_MODE = stringPreferencesKey("numbering_mode")
  }

  override val preferencesFlow: Flow<AppPreferences> =
    context.lishPreferencesDataStore.data.map { prefs ->
      val folderUri = prefs[Keys.LAST_FOLDER_URI]
      val folderName = prefs[Keys.LAST_FOLDER_NAME]
      val folder = if (!folderUri.isNullOrBlank() && !folderName.isNullOrBlank()) {
        FolderInfo(folderUri, folderName)
      } else {
        null
      }

      val viewMode = prefs[Keys.VIEW_MODE]?.let { raw ->
        runCatching { ViewMode.valueOf(raw) }.getOrNull()
      } ?: ViewMode.LIST

      val sortField = prefs[Keys.SORT_FIELD]?.let { raw ->
        runCatching { SortField.valueOf(raw) }.getOrNull()
      } ?: SortField.NAME

      val sortDirection = prefs[Keys.SORT_DIRECTION]?.let { raw ->
        runCatching { SortDirection.valueOf(raw) }.getOrNull()
      } ?: SortDirection.ASCENDING

      val processed = prefs[Keys.PROCESSED_URIS] ?: emptySet()

      val numberingMode = prefs[Keys.NUMBERING_MODE]?.let { raw ->
        runCatching { NumberingMode.valueOf(raw) }.getOrNull()
      } ?: NumberingMode.PRESERVE_NUMBER

      AppPreferences(
        lastFolder = folder,
        viewMode = viewMode,
        sortConfig = SortConfig(sortField, sortDirection),
        processedUris = processed,
        numberingMode = numberingMode,
      )
    }

  override suspend fun saveLastFolder(treeUriString: String, displayName: String) {
    context.lishPreferencesDataStore.edit { prefs ->
      prefs[Keys.LAST_FOLDER_URI] = treeUriString
      prefs[Keys.LAST_FOLDER_NAME] = displayName
    }
  }

  override suspend fun clearLastFolder() {
    context.lishPreferencesDataStore.edit { prefs ->
      prefs.remove(Keys.LAST_FOLDER_URI)
      prefs.remove(Keys.LAST_FOLDER_NAME)
    }
  }

  override suspend fun saveViewMode(viewMode: ViewMode) {
    context.lishPreferencesDataStore.edit { prefs ->
      prefs[Keys.VIEW_MODE] = viewMode.name
    }
  }

  override suspend fun saveSortConfig(sortConfig: SortConfig) {
    context.lishPreferencesDataStore.edit { prefs ->
      prefs[Keys.SORT_FIELD] = sortConfig.field.name
      prefs[Keys.SORT_DIRECTION] = sortConfig.direction.name
    }
  }

  override suspend fun saveNumberingMode(numberingMode: NumberingMode) {
    context.lishPreferencesDataStore.edit { prefs ->
      prefs[Keys.NUMBERING_MODE] = numberingMode.name
    }
  }

  override suspend fun toggleProcessedUri(uriString: String) {
    context.lishPreferencesDataStore.edit { prefs ->
      val current = prefs[Keys.PROCESSED_URIS] ?: emptySet()
      prefs[Keys.PROCESSED_URIS] = if (uriString in current) {
        current - uriString
      } else {
        current + uriString
      }
    }
  }

  override suspend fun migrateProcessedUri(
    oldUriString: String,
    newUriString: String,
    markNewProcessed: Boolean,
  ) {
    context.lishPreferencesDataStore.edit { prefs ->
      val current = (prefs[Keys.PROCESSED_URIS] ?: emptySet()).toMutableSet()
      val wasProcessed = current.remove(oldUriString)
      if (markNewProcessed || wasProcessed) {
        current.add(newUriString)
      }
      prefs[Keys.PROCESSED_URIS] = current
    }
  }

  override suspend fun removeProcessedUris(uriStrings: Set<String>) {
    if (uriStrings.isEmpty()) return
    context.lishPreferencesDataStore.edit { prefs ->
      val current = prefs[Keys.PROCESSED_URIS] ?: emptySet()
      prefs[Keys.PROCESSED_URIS] = current - uriStrings
    }
  }

  override suspend fun clearProcessedUris() {
    context.lishPreferencesDataStore.edit { prefs ->
      prefs.remove(Keys.PROCESSED_URIS)
    }
  }
}
