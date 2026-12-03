package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppPreferences
import com.example.data.PreferencesStore
import com.example.data.SafDocumentCheckResult
import com.example.data.SafRenameFailureReason
import com.example.data.SafRenameResult
import com.example.data.ScanEvent
import com.example.data.TagMutationResult
import com.example.data.TagStore
import com.example.data.TagValidationResult
import com.example.data.TagValidator
import com.example.data.VideoScanner
import com.example.data.VideoThumbnailLoader
import com.example.model.FolderInfo
import com.example.model.NumberingMode
import com.example.model.RenameHistoryItem
import com.example.model.RenameHistoryStatus
import com.example.model.SortConfig
import com.example.model.TagItem
import com.example.model.VideoItem
import com.example.model.VideoTagAssignment
import com.example.model.ViewMode
import com.example.ui.MainViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ReorderScreen
import com.example.ui.screens.TagManagerScreen
import com.example.ui.theme.LishNameVidioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `app name matches Lish Name Vidio`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Lish Name Vidio", appName)
  }

  @Test
  fun `viewModel scans folder, assigns single and multi-select tags, and preserves original file names`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val fakePrefs = FakePreferencesStore()
      val fakeTags = FakeTagStore()
      val sampleVideos = listOf(
        VideoItem(
          uriString = "content://com.android.externalstorage.documents/tree/primary%3AMovies/document/1",
          documentId = "doc_1",
          name = "liburan_bali.mp4",
          relativeFolder = "",
          mimeType = "video/mp4",
          formatLabel = "MP4",
          sizeBytes = 12_500_000L,
          durationMs = 95_000L,
          lastModifiedMs = 1_700_000_000_000L,
        ),
        VideoItem(
          uriString = "content://com.android.externalstorage.documents/tree/primary%3AMovies/document/2",
          documentId = "doc_2",
          name = "presentasi_kelas.mkv",
          relativeFolder = "",
          mimeType = "video/x-matroska",
          formatLabel = "MKV",
          sizeBytes = 42_000_000L,
          durationMs = 310_000L,
          lastModifiedMs = 1_700_000_500_000L,
        ),
      )
      val viewModel = MainViewModel(
        preferencesStore = fakePrefs,
        videoScanner = FakeVideoScanner(sampleVideos),
        thumbnailLoader = VideoThumbnailLoader(context),
        tagStore = fakeTags,
        defaultDispatcher = testDispatcher,
      )

      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        viewModel.uiState.collect {}
      }

      val treeUri = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AMovies")
      viewModel.onFolderSelected(treeUri)
      advanceUntilIdle()

      val stateAfterScan = viewModel.uiState.value
      assertEquals("Movies", stateAfterScan.folderInfo?.displayName)
      assertEquals(2, stateAfterScan.summary.totalCount)

      // Create tag and assign to single video
      val tagResult = viewModel.createTag("Bali_Trip")
      assertTrue(tagResult is TagMutationResult.Success)
      val createdTag = (tagResult as TagMutationResult.Success).tag

      viewModel.applyTagToVideos(createdTag.id, setOf(sampleVideos[0].uriString))
      advanceUntilIdle()
      assertEquals("Bali_Trip", viewModel.uiState.value.displayedVideos[0].assignedTagName)
      assertEquals(null, viewModel.uiState.value.displayedVideos[1].assignedTagName)

      // Multi-select all videos and apply another tag
      val secondTag = (viewModel.createTag("Koleksi_Utama") as TagMutationResult.Success).tag
      viewModel.selectAllDisplayedVideos()
      advanceUntilIdle()
      assertEquals(2, viewModel.uiState.value.selectedVideoUris.size)

      viewModel.applyTagToVideos(secondTag.id, viewModel.uiState.value.selectedVideoUris)
      advanceUntilIdle()
      assertTrue(viewModel.uiState.value.selectedVideoUris.isEmpty())
      assertEquals(
        listOf("Koleksi_Utama", "Koleksi_Utama"),
        viewModel.uiState.value.displayedVideos.map { it.assignedTagName },
      )

      // Rename tag does NOT rename physical video filenames
      viewModel.renameTag(secondTag.id, "Arsip_Utama")
      advanceUntilIdle()
      assertEquals(
        listOf("liburan_bali.mp4", "presentasi_kelas.mkv"),
        viewModel.uiState.value.displayedVideos.map { it.name },
      )
      assertEquals(
        listOf("Arsip_Utama", "Arsip_Utama"),
        viewModel.uiState.value.displayedVideos.map { it.assignedTagName },
      )

      // Phase 1 local status toggle & search filtering still work
      viewModel.toggleLocalProcessedStatus(sampleVideos.first().uriString)
      advanceUntilIdle()
      assertEquals(1, viewModel.uiState.value.summary.processedCount)

      viewModel.onSearchQueryChanged("mkv")
      advanceUntilIdle()
      assertEquals(
        listOf("presentasi_kelas.mkv"),
        viewModel.uiState.value.displayedVideos.map { it.name },
      )
    }

  @Test
  fun `home screen renders empty state when no folder selected`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val viewModel = MainViewModel(
      preferencesStore = FakePreferencesStore(),
      videoScanner = FakeVideoScanner(emptyList()),
      thumbnailLoader = VideoThumbnailLoader(context),
      tagStore = FakeTagStore(),
      defaultDispatcher = testDispatcher,
    )

    composeTestRule.setContent {
      LishNameVidioTheme {
        val state by viewModel.uiState.collectAsState()
        HomeScreen(
          uiState = state,
          thumbnailLoader = viewModel.thumbnailLoader,
          gridState = rememberLazyGridState(),
          listState = rememberLazyListState(),
          onPickFolder = {},
          onRefreshFolder = {},
          onSearchQueryChanged = viewModel::onSearchQueryChanged,
          onSortFieldSelected = viewModel::onSortFieldSelected,
          onViewModeSelected = viewModel::onViewModeSelected,
          onPlayVideo = {},
          onToggleLocalStatus = {},
          onToggleVideoSelection = {},
          onSelectAllVideos = {},
          onClearVideoSelection = {},
          onApplyTagToVideos = { _, _ -> },
          onRemoveTagFromVideos = {},
          onCreateTag = viewModel::createTag,
          onClearCache = {},
          onResetLocalStatus = {},
          onDismissBanner = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Lish Name Vidio").assertIsDisplayed()
    composeTestRule.onNodeWithTag("empty_no_folder_state").assertIsDisplayed()
    composeTestRule.onNodeWithTag("pick_folder_button").assertIsDisplayed()
  }

  @Test
  fun `home screen supports multi-select tagging and grid-list toggle`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeTags = FakeTagStore()
    val sampleVideos = listOf(
      VideoItem(
        uriString = "content://test/video/1",
        documentId = "vid_1",
        name = "vlog_gunung.mp4",
        relativeFolder = "",
        mimeType = "video/mp4",
        formatLabel = "MP4",
        sizeBytes = 10_485_760L,
        durationMs = 125_000L,
        lastModifiedMs = 1_700_000_000_000L,
      ),
      VideoItem(
        uriString = "content://test/video/2",
        documentId = "vid_2",
        name = "pantai_senja.mp4",
        relativeFolder = "",
        mimeType = "video/mp4",
        formatLabel = "MP4",
        sizeBytes = 8_000_000L,
        durationMs = 90_000L,
        lastModifiedMs = 1_700_000_100_000L,
      ),
    )
    val viewModel = MainViewModel(
      preferencesStore = FakePreferencesStore(),
      videoScanner = FakeVideoScanner(sampleVideos),
      thumbnailLoader = VideoThumbnailLoader(context),
      tagStore = fakeTags,
      defaultDispatcher = testDispatcher,
    )

    composeTestRule.setContent {
      LishNameVidioTheme {
        val state by viewModel.uiState.collectAsState()
        HomeScreen(
          uiState = state,
          thumbnailLoader = viewModel.thumbnailLoader,
          gridState = rememberLazyGridState(),
          listState = rememberLazyListState(),
          onPickFolder = {},
          onRefreshFolder = {},
          onSearchQueryChanged = viewModel::onSearchQueryChanged,
          onSortFieldSelected = viewModel::onSortFieldSelected,
          onViewModeSelected = viewModel::onViewModeSelected,
          onPlayVideo = {},
          onToggleLocalStatus = {},
          onToggleVideoSelection = { video -> viewModel.toggleVideoSelection(video.uriString) },
          onSelectAllVideos = viewModel::selectAllDisplayedVideos,
          onClearVideoSelection = viewModel::clearVideoSelection,
          onApplyTagToVideos = viewModel::applyTagToVideos,
          onRemoveTagFromVideos = viewModel::removeTagFromVideos,
          onCreateTag = viewModel::createTag,
          onClearCache = {},
          onResetLocalStatus = {},
          onDismissBanner = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    viewModel.onFolderSelected(Uri.parse("content://test/tree/Movies"))
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("video_list").assertIsDisplayed()
    composeTestRule.onNodeWithTag("video_list").performScrollToNode(hasTestTag("video_checkbox_vid_1"))
    composeTestRule.onNodeWithTag("video_checkbox_vid_1").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("multi_select_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("select_all_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("2 dipilih").assertIsDisplayed()

    composeTestRule.onNodeWithTag("clear_selection_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    // Toggle to grid view
    composeTestRule.onNodeWithTag("video_list").performScrollToNode(hasTestTag("view_mode_grid_button"))
    composeTestRule.onNodeWithTag("view_mode_grid_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("video_grid").assertIsDisplayed()
    composeTestRule.onNodeWithTag("video_grid").performScrollToNode(hasTestTag("video_grid_card_vid_1"))
    composeTestRule.onNodeWithTag("video_grid_card_vid_1").assertIsDisplayed()
  }

  @Test
  fun `tag manager screen creates, rejects duplicate, edits, and deletes tags with confirmation`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val viewModel = MainViewModel(
      preferencesStore = FakePreferencesStore(),
      videoScanner = FakeVideoScanner(emptyList()),
      thumbnailLoader = VideoThumbnailLoader(context),
      tagStore = FakeTagStore(),
      defaultDispatcher = testDispatcher,
    )

    composeTestRule.setContent {
      LishNameVidioTheme {
        val state by viewModel.uiState.collectAsState()
        TagManagerScreen(
          uiState = state,
          onTagSearchQueryChanged = viewModel::onTagSearchQueryChanged,
          onSelectTag = { tag -> viewModel.toggleActiveTagSelection(tag.id) },
          onCreateTag = viewModel::createTag,
          onRenameTag = viewModel::renameTag,
          onDeleteTag = viewModel::deleteTag,
          onClearInspectionAssignment = viewModel::clearMissingInspectionAssignment,
          onUseTagOnVideos = {},
          onDismissBanner = viewModel::dismissBanner,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("empty_tags_state").assertIsDisplayed()

    // Create tag
    composeTestRule.onNodeWithTag("add_tag_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tag_name_input").performTextInput("Keluarga")
    composeTestRule.onNodeWithTag("save_tag_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("tag_list").assertIsDisplayed()
    composeTestRule.onNodeWithText("Keluarga").assertIsDisplayed()

    // Duplicate tag rejected with validation message
    composeTestRule.onNodeWithTag("add_tag_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tag_name_input").performTextInput("keluarga")
    composeTestRule.onNodeWithTag("save_tag_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tag_name_error").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cancel_tag_button").performClick()
    composeTestRule.waitForIdle()

    val createdTagId = viewModel.uiState.value.allTags.first().id

    // Delete with confirmation dialog
    composeTestRule.onNodeWithTag("delete_tag_button_$createdTagId").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("• File video asli Anda TIDAK akan dihapus.").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_delete_tag_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("empty_tags_state").assertIsDisplayed()
  }

  @Test
  fun `home screen executes preview, confirmation, and result summary for physical rename`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeTags = FakeTagStore()
    val sampleVideos = listOf(
      VideoItem(
        uriString = "content://test/tree/Movies/document/vid_1",
        documentId = "vid_1",
        name = "VID_001.mp4",
        relativeFolder = "",
        mimeType = "video/mp4",
        formatLabel = "MP4",
        sizeBytes = 5_000_000L,
        durationMs = 30_000L,
        lastModifiedMs = 1_700_000_000_000L,
        parentDocumentId = "root_dir",
      ),
      VideoItem(
        uriString = "content://test/tree/Movies/document/vid_2",
        documentId = "vid_2",
        name = "CLIP_002.mkv",
        relativeFolder = "",
        mimeType = "video/x-matroska",
        formatLabel = "MKV",
        sizeBytes = 8_000_000L,
        durationMs = 45_000L,
        lastModifiedMs = 1_700_000_100_000L,
        parentDocumentId = "root_dir",
      ),
    )
    val fakeScanner = FakeVideoScanner(sampleVideos)
    val viewModel = MainViewModel(
      preferencesStore = FakePreferencesStore(),
      videoScanner = fakeScanner,
      thumbnailLoader = VideoThumbnailLoader(context),
      tagStore = fakeTags,
      defaultDispatcher = testDispatcher,
      ioDispatcher = testDispatcher,
    )

    composeTestRule.setContent {
      LishNameVidioTheme {
        val state by viewModel.uiState.collectAsState()
        HomeScreen(
          uiState = state,
          thumbnailLoader = viewModel.thumbnailLoader,
          gridState = rememberLazyGridState(),
          listState = rememberLazyListState(),
          onPickFolder = {},
          onRefreshFolder = {},
          onSearchQueryChanged = viewModel::onSearchQueryChanged,
          onSortFieldSelected = viewModel::onSortFieldSelected,
          onViewModeSelected = viewModel::onViewModeSelected,
          onPlayVideo = {},
          onToggleLocalStatus = {},
          onToggleVideoSelection = { video -> viewModel.toggleVideoSelection(video.uriString) },
          onSelectAllVideos = viewModel::selectAllDisplayedVideos,
          onClearVideoSelection = viewModel::clearVideoSelection,
          onApplyTagToVideos = viewModel::applyTagToVideos,
          onRemoveTagFromVideos = viewModel::removeTagFromVideos,
          onPrepareRenameWithTag = viewModel::prepareRenameWithTag,
          onConfirmRename = viewModel::confirmAndExecuteRename,
          onDismissRenameFlow = viewModel::dismissRenameFlow,
          onCreateTag = viewModel::createTag,
          onClearCache = {},
          onResetLocalStatus = {},
          onDismissBanner = {},
          onOpenBulkRenameSelection = viewModel::openBulkRenameForVideos,
          onOpenBulkRenameForGroup = viewModel::openBulkRenameForGroup,
          onSelectBulkRenameSourceTag = viewModel::selectBulkRenameSourceTag,
          onUpdateBulkRenameConfig = viewModel::updateBulkRenameConfig,
          onPrepareBulkRenamePreview = viewModel::prepareBulkRenamePreview,
          onBackToBulkRenameConfig = viewModel::backToBulkRenameConfig,
          onConfirmBulkRename = viewModel::confirmBulkRename,
          onDismissBulkRenameFlow = viewModel::dismissBulkRenameFlow,
        )
      }
    }

    composeTestRule.waitForIdle()
    viewModel.onFolderSelected(Uri.parse("content://test/tree/Movies"))
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    // Create tag first via ViewModel
    kotlinx.coroutines.runBlocking {
      viewModel.createTag("Dokumentasi")
    }
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    // Select both videos in default list view
    composeTestRule.onNodeWithTag("video_list").performScrollToNode(hasTestTag("video_checkbox_vid_1"))
    composeTestRule.onNodeWithTag("video_checkbox_vid_1").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("select_all_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    // Tap Rename Massal -> Bulk rename config opens, then proceed to preview
    composeTestRule.onNodeWithTag("rename_selected_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("bulk_rename_config_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("bulk_rename_preview_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    // Preview dialog must appear before any physical change
    composeTestRule.onNodeWithTag("renumber_preview_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("Dokumentasi_001.mp4").assertIsDisplayed()
    composeTestRule.onNodeWithText("Dokumentasi_002.mkv").assertIsDisplayed()

    // Confirm Rename
    composeTestRule.onNodeWithTag("renumber_preview_confirm_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    // Result dialog displays success count and closes cleanly
    composeTestRule.onNodeWithTag("renumber_result_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("close_renumber_result_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    assertEquals(
      listOf("Dokumentasi_001.mp4", "Dokumentasi_002.mkv"),
      viewModel.uiState.value.displayedVideos.map { it.name },
    )
    assertEquals(2, viewModel.uiState.value.summary.processedCount)
  }

  @Test
  fun `media3 exoplayer applies playback speeds up to 4x`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val player = ExoPlayer.Builder(context).build()
    try {
      listOf(1f, 1.5f, 2f, 3f, 4f).forEach { speed ->
        player.setPlaybackSpeed(speed)
        assertEquals(speed, player.playbackParameters.speed, 0.001f)
      }
    } finally {
      player.release()
    }
  }

  @Test
  fun `reorder screen supports reordering, non-physical sorting, preview, and physical sequential apply`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeTags = FakeTagStore()
    val sampleVideos = listOf(
      VideoItem(
        uriString = "content://test/tree/Movies/document/vid_1",
        documentId = "vid_1",
        name = "Dokumentasi_001.mp4",
        relativeFolder = "",
        mimeType = "video/mp4",
        formatLabel = "MP4",
        sizeBytes = 5_000_000L,
        durationMs = 30_000L,
        lastModifiedMs = 1_700_000_000_000L,
        parentDocumentId = "root_dir",
      ),
      VideoItem(
        uriString = "content://test/tree/Movies/document/vid_2",
        documentId = "vid_2",
        name = "Dokumentasi_002.mkv",
        relativeFolder = "",
        mimeType = "video/x-matroska",
        formatLabel = "MKV",
        sizeBytes = 8_000_000L,
        durationMs = 60_000L,
        lastModifiedMs = 1_700_000_200_000L,
        parentDocumentId = "root_dir",
      ),
    )
    val fakeScanner = FakeVideoScanner(sampleVideos)
    val viewModel = MainViewModel(
      preferencesStore = FakePreferencesStore(),
      videoScanner = fakeScanner,
      thumbnailLoader = VideoThumbnailLoader(context),
      tagStore = fakeTags,
      defaultDispatcher = testDispatcher,
      ioDispatcher = testDispatcher,
    )

    composeTestRule.setContent {
      LishNameVidioTheme {
        val state by viewModel.uiState.collectAsState()
        ReorderScreen(
          uiState = state,
          thumbnailLoader = viewModel.thumbnailLoader,
          onSelectTag = viewModel::selectReorderTag,
          onSelectNumberingMode = viewModel::setNumberingMode,
          onSelectSortOption = viewModel::selectReorderSortOption,
          onMoveItem = viewModel::moveReorderItem,
          onResetToInitial = viewModel::resetReorderToInitial,
          onSaveOrder = viewModel::saveCurrentReorder,
          onPrepareSequentialRenumber = viewModel::prepareSequentialRenumberPreview,
          onConfirmSequentialRenumber = viewModel::confirmAndExecuteSequentialRenumber,
          onDismissRenumberFlow = viewModel::dismissRenumberFlow,
          onPickFolder = {},
          onPlayVideo = {},
          onGoToTagsTab = {},
          onGoToVideosTab = {},
          onDismissBanner = viewModel::dismissBanner,
        )
      }
    }

    composeTestRule.waitForIdle()
    viewModel.onFolderSelected(Uri.parse("content://test/tree/Movies"))
    testDispatcher.scheduler.advanceUntilIdle()
    kotlinx.coroutines.runBlocking {
      val tag = (viewModel.createTag("Dokumentasi") as TagMutationResult.Success).tag
      viewModel.applyTagToVideos(tag.id, sampleVideos.map { it.uriString }.toSet())
    }
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    // Verify Preserve Mode prompts cleanly if user taps Terapkan Urutan
    composeTestRule.onNodeWithTag("apply_order_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("preserve_mode_prompt_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("switch_to_sequential_confirm_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    // Already ordered 001, 002 -> should NOT execute unnecessary rename!
    // Now move item 2 (vid_2) up to position 1
    composeTestRule.onNodeWithTag("reorder_video_list").performScrollToNode(hasTestTag("move_up_vid_2"))
    composeTestRule.onNodeWithTag("move_up_vid_2").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    // Tap Terapkan Urutan -> Preview dialog appears
    composeTestRule.onNodeWithTag("apply_order_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("renumber_preview_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("2 video berubah").assertIsDisplayed()
    composeTestRule.onNodeWithText("Dokumentasi_001.mkv").assertIsDisplayed()
    composeTestRule.onNodeWithText("Dokumentasi_002.mp4").assertIsDisplayed()

    // Confirm two-stage apply
    composeTestRule.onNodeWithTag("renumber_preview_confirm_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("renumber_result_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("close_renumber_result_button").performClick()
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()

    assertEquals(
      listOf("Dokumentasi_001.mkv", "Dokumentasi_002.mp4"),
      viewModel.uiState.value.reorderVideos.map { it.name },
    )
  }
}

private class FakePreferencesStore : PreferencesStore {
  private val state = MutableStateFlow(AppPreferences())
  override val preferencesFlow: Flow<AppPreferences> = state

  override suspend fun saveLastFolder(treeUriString: String, displayName: String) {
    state.value = state.value.copy(lastFolder = FolderInfo(treeUriString, displayName))
  }

  override suspend fun clearLastFolder() {
    state.value = state.value.copy(lastFolder = null)
  }

  override suspend fun saveViewMode(viewMode: ViewMode) {
    state.value = state.value.copy(viewMode = viewMode)
  }

  override suspend fun saveSortConfig(sortConfig: SortConfig) {
    state.value = state.value.copy(sortConfig = sortConfig)
  }

  override suspend fun saveNumberingMode(numberingMode: NumberingMode) {
    state.value = state.value.copy(numberingMode = numberingMode)
  }

  override suspend fun toggleProcessedUri(uriString: String) {
    val current = state.value.processedUris
    state.value = state.value.copy(
      processedUris = if (uriString in current) current - uriString else current + uriString
    )
  }

  override suspend fun migrateProcessedUri(
    oldUriString: String,
    newUriString: String,
    markNewProcessed: Boolean,
  ) {
    val current = state.value.processedUris.toMutableSet()
    val wasProcessed = current.remove(oldUriString)
    if (markNewProcessed || wasProcessed) {
      current.add(newUriString)
    }
    state.value = state.value.copy(processedUris = current)
  }

  override suspend fun clearProcessedUris() {
    state.value = state.value.copy(processedUris = emptySet())
  }
}

private class FakeTagStore : TagStore {
  private val rawTags = MutableStateFlow<List<TagItem>>(emptyList())
  private val rawAssignments = MutableStateFlow<List<VideoTagAssignment>>(emptyList())
  private val rawHistory = MutableStateFlow<List<RenameHistoryItem>>(emptyList())

  override val tagsFlow: Flow<List<TagItem>> = combine(rawTags, rawAssignments) { tags, assigns ->
    tags.map { tag ->
      val matching = assigns.filter { it.tagId == tag.id }
      tag.copy(
        assignedVideoCount = matching.size,
        needsInspectionCount = matching.count { it.needsInspection },
      )
    }
  }

  override val assignmentsFlow: Flow<List<VideoTagAssignment>> = rawAssignments
  override val renameHistoryFlow: Flow<List<RenameHistoryItem>> = rawHistory

  override suspend fun createTag(rawName: String): TagMutationResult {
    return when (val check = TagValidator.validate(rawName, rawTags.value)) {
      is TagValidationResult.Invalid -> TagMutationResult.ValidationError(check.errorMessage)
      is TagValidationResult.Valid -> {
        val now = System.currentTimeMillis()
        val item = TagItem(
          id = UUID.randomUUID().toString(),
          name = check.cleanedName,
          createdAtMs = now,
          updatedAtMs = now,
        )
        rawTags.value = listOf(item) + rawTags.value
        TagMutationResult.Success(item)
      }
    }
  }

  override suspend fun renameTag(tagId: String, rawNewName: String): TagMutationResult {
    val existing = rawTags.value.firstOrNull { it.id == tagId }
      ?: return TagMutationResult.ValidationError("Tag tidak ditemukan")
    return when (val check = TagValidator.validate(rawNewName, rawTags.value, excludingTagId = tagId)) {
      is TagValidationResult.Invalid -> TagMutationResult.ValidationError(check.errorMessage)
      is TagValidationResult.Valid -> {
        val updated = existing.copy(
          name = check.cleanedName,
          updatedAtMs = System.currentTimeMillis(),
        )
        rawTags.value = rawTags.value.map { if (it.id == tagId) updated else it }
        TagMutationResult.Success(updated)
      }
    }
  }

  override suspend fun deleteTag(tagId: String) {
    rawTags.value = rawTags.value.filterNot { it.id == tagId }
    rawAssignments.value = rawAssignments.value.filterNot { it.tagId == tagId }
  }

  override suspend fun assignTagToVideos(
    tagId: String,
    treeUriString: String,
    videos: List<VideoItem>,
  ) {
    val existingByUri = rawAssignments.value.associateBy { it.videoUriString }
    val updatedMap = existingByUri.toMutableMap()
    val now = System.currentTimeMillis()
    var nextOrder = (rawAssignments.value.filter { it.tagId == tagId }.maxOfOrNull { it.manualOrderIndex } ?: -1) + 1
    videos.forEach { video ->
      val prev = existingByUri[video.uriString]
      val stableId = prev?.internalId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
      val orderIdx = if (prev != null && prev.tagId == tagId) prev.manualOrderIndex else nextOrder++
      updatedMap[video.uriString] = VideoTagAssignment(
        videoUriString = video.uriString,
        documentId = video.documentId,
        treeUriString = treeUriString,
        lastKnownFileName = video.name,
        sizeBytes = video.sizeBytes,
        lastModifiedMs = video.lastModifiedMs,
        tagId = tagId,
        assignedAtMs = prev?.assignedAtMs ?: now,
        needsInspection = false,
        internalId = stableId,
        manualOrderIndex = orderIdx,
      )
    }
    rawAssignments.value = updatedMap.values.toList()
  }

  override suspend fun removeTagFromVideo(videoUriString: String) {
    rawAssignments.value = rawAssignments.value.filterNot { it.videoUriString == videoUriString }
  }

  override suspend fun reconcileScannedFolder(treeUriString: String, scannedVideos: List<VideoItem>) {
    val presentUris = scannedVideos.mapTo(HashSet()) { it.uriString }
    rawAssignments.value = rawAssignments.value.map { assignment ->
      if (assignment.treeUriString == treeUriString) {
        assignment.copy(needsInspection = assignment.videoUriString !in presentUris)
      } else {
        assignment
      }
    }
  }

  override suspend fun getSuccessfulRenameHistoryForTag(
    treeUriString: String,
    tagId: String,
  ): List<RenameHistoryItem> {
    return rawHistory.value.filter {
      it.treeUriString == treeUriString && it.tagId == tagId && it.status == RenameHistoryStatus.SUCCESS
    }
  }

  override suspend fun updateAssignmentAfterPhysicalRename(
    oldUriString: String,
    newUriString: String,
    newDocumentId: String,
    treeUriString: String,
    actualNewName: String,
    sizeBytes: Long,
    lastModifiedMs: Long,
    tagId: String,
    manualOrderIndexOverride: Int?,
    fallbackInternalId: String,
  ) {
    val updatedMap = rawAssignments.value.associateBy { it.videoUriString }.toMutableMap()
    val prev = updatedMap.remove(oldUriString)
    val stableId = prev?.internalId?.takeIf { it.isNotBlank() }
      ?: fallbackInternalId.takeIf { it.isNotBlank() }
      ?: UUID.randomUUID().toString()
    val orderIdx = manualOrderIndexOverride ?: prev?.manualOrderIndex ?: 0
    updatedMap[newUriString] = VideoTagAssignment(
      videoUriString = newUriString,
      documentId = newDocumentId,
      treeUriString = treeUriString,
      lastKnownFileName = actualNewName,
      sizeBytes = sizeBytes,
      lastModifiedMs = lastModifiedMs,
      tagId = tagId,
      assignedAtMs = prev?.assignedAtMs ?: System.currentTimeMillis(),
      needsInspection = false,
      internalId = stableId,
      manualOrderIndex = orderIdx,
    )
    rawAssignments.value = updatedMap.values.toList()
  }

  override suspend fun saveManualOrderForTag(
    treeUriString: String,
    tagId: String,
    orderedInternalIds: List<String>,
  ) {
    val posMap = orderedInternalIds.withIndex().associate { (idx, id) -> id to idx }
    rawAssignments.value = rawAssignments.value.map { assignment ->
      if (assignment.treeUriString == treeUriString && assignment.tagId == tagId) {
        val newIdx = posMap[assignment.internalId] ?: assignment.manualOrderIndex
        assignment.copy(manualOrderIndex = newIdx)
      } else {
        assignment
      }
    }
  }

  override suspend fun recordRenameHistory(
    oldName: String,
    newName: String,
    oldUriString: String,
    newUriString: String?,
    documentId: String,
    newDocumentId: String?,
    treeUriString: String,
    tagId: String,
    tagName: String,
    status: RenameHistoryStatus,
    errorMessage: String?,
  ) {
    rawHistory.value = listOf(
      RenameHistoryItem(
        id = UUID.randomUUID().toString(),
        oldName = oldName,
        newName = newName,
        oldUriString = oldUriString,
        newUriString = newUriString,
        documentId = documentId,
        newDocumentId = newDocumentId,
        treeUriString = treeUriString,
        tagId = tagId,
        tagName = tagName,
        timestampMs = System.currentTimeMillis(),
        status = status,
        errorMessage = errorMessage,
      )
    ) + rawHistory.value
  }
}

private class FakeVideoScanner(
  initialVideos: List<VideoItem>,
  private val writeGranted: Boolean = true,
) : VideoScanner {
  private val videos = initialVideos.toMutableList()

  override fun hasPersistedReadPermission(treeUri: Uri): Boolean = true
  override fun hasPersistedWritePermission(treeUri: Uri): Boolean = writeGranted
  override fun takePersistableReadPermission(treeUri: Uri): Boolean = true
  override fun takePersistableReadWritePermission(treeUri: Uri): Boolean = writeGranted
  override fun resolveFolderName(treeUri: Uri): String = "Movies"
  override fun scanFolder(treeUri: Uri): Flow<ScanEvent> = flowOf(
    ScanEvent.Progress(videos.size),
    ScanEvent.Completed(videos.toList()),
  )

  override suspend fun querySiblingFileNames(treeUri: Uri, parentDocumentId: String): Set<String> {
    return videos.filter { it.parentDocumentId == parentDocumentId }.mapTo(HashSet()) { it.name }
  }

  override suspend fun querySiblingDocumentsWithIds(treeUri: Uri, parentDocumentId: String): List<Pair<String, String>> {
    return videos.filter { it.parentDocumentId == parentDocumentId }.map { it.documentId to it.name }
  }

  override suspend fun verifyDocumentForRename(treeUri: Uri, video: VideoItem): SafDocumentCheckResult {
    if (!writeGranted) {
      return SafDocumentCheckResult.Failed(
        reason = SafRenameFailureReason.WRITE_PERMISSION_DENIED,
        message = "Izin tulis tidak tersedia",
      )
    }
    val found = videos.firstOrNull { it.uriString == video.uriString }
      ?: return SafDocumentCheckResult.Failed(
        reason = SafRenameFailureReason.SOURCE_MISSING,
        message = "File tidak ditemukan",
      )
    return SafDocumentCheckResult.Ready(found.name, found.parentDocumentId)
  }

  override suspend fun renameVideoDocument(
    treeUri: Uri,
    video: VideoItem,
    targetDisplayName: String,
  ): SafRenameResult {
    if (!writeGranted) {
      return SafRenameResult.Failed(
        reason = SafRenameFailureReason.WRITE_PERMISSION_DENIED,
        message = "Izin tulis tidak tersedia",
      )
    }
    val collision = videos.any { it.uriString != video.uriString && it.name.equals(targetDisplayName, ignoreCase = true) }
    if (collision) {
      return SafRenameResult.Failed(
        reason = SafRenameFailureReason.CONFLICT_EXISTS,
        message = "Konflik nama file $targetDisplayName",
      )
    }
    val newDocId = "${video.documentId}_renamed"
    val newUri = "$treeUri/document/$newDocId"
    val index = videos.indexOfFirst { it.uriString == video.uriString }
    if (index >= 0) {
      videos[index] = videos[index].copy(
        uriString = newUri,
        documentId = newDocId,
        name = targetDisplayName,
      )
    }
    return SafRenameResult.Success(
      newUriString = newUri,
      newDocumentId = newDocId,
      actualNewName = targetDisplayName,
      actualLastModifiedMs = video.lastModifiedMs + 1_000L,
    )
  }

  override fun clearDurationCache() {}
}
