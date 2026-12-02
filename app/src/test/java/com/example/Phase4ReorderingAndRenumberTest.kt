package com.example

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppPreferences
import com.example.data.DataStorePreferencesRepository
import com.example.data.PreferencesStore
import com.example.data.RenameNumberingEngine
import com.example.data.RoomTagRepository
import com.example.data.SafRenameResult
import com.example.data.SafVideoScannerRepository
import com.example.data.ScanEvent
import com.example.data.TagMutationResult
import com.example.data.TwoStageRenumberCoordinator
import com.example.data.VideoScanner
import com.example.data.VideoThumbnailLoader
import com.example.data.local.LishDatabase
import com.example.model.FolderInfo
import com.example.model.NumberingMode
import com.example.model.RenumberFlowState
import com.example.model.ReorderSortOption
import com.example.model.SortConfig
import com.example.model.SortDirection
import com.example.model.SortField
import com.example.model.VideoItem
import com.example.model.ViewMode
import com.example.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4ReorderingAndRenumberTest {

  private lateinit var context: Context
  private lateinit var provider: FakePhase4DocumentsProvider
  private lateinit var scanner: SafVideoScannerRepository
  private lateinit var db: LishDatabase
  private lateinit var tagRepo: RoomTagRepository
  private lateinit var prefsRepo: DataStorePreferencesRepository
  private lateinit var thumbLoader: VideoThumbnailLoader

  private val authority = "com.example.phase4.documents"
  private val treeUri = DocumentsContract.buildTreeDocumentUri(authority, "root_dir")
  private val treeUriString = treeUri.toString()
  private val dbName = "phase4_integration_test.db"

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.deleteDatabase(dbName)
    context.getSharedPreferences("phase4_test_prefs", Context.MODE_PRIVATE).edit().clear().commit()

    provider = Robolectric.buildContentProvider(FakePhase4DocumentsProvider::class.java)
      .create(authority)
      .get()
    scanner = SafVideoScannerRepository(context)
    db = Room.databaseBuilder(context, LishDatabase::class.java, dbName)
      .addMigrations(LishDatabase.MIGRATION_1_2, LishDatabase.MIGRATION_2_3)
      .allowMainThreadQueries()
      .build()
    tagRepo = RoomTagRepository(db.tagDao())
    prefsRepo = DataStorePreferencesRepository(context)
    thumbLoader = VideoThumbnailLoader(context)

    grantReadWritePermission()
  }

  @After
  fun tearDown() {
    db.close()
    context.deleteDatabase(dbName)
    context.getSharedPreferences("phase4_test_prefs", Context.MODE_PRIVATE).edit().clear().commit()
  }

  private fun grantReadWritePermission() {
    context.contentResolver.takePersistableUriPermission(
      treeUri,
      Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
    )
  }

  private fun buildVideoItem(
    docId: String,
    name: String,
    mimeType: String = "video/mp4",
    formatLabel: String = "MP4",
    durationMs: Long = 10_000L,
    lastModifiedMs: Long = 1_000L,
  ): VideoItem {
    return VideoItem(
      uriString = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId).toString(),
      documentId = docId,
      name = name,
      relativeFolder = "",
      mimeType = mimeType,
      formatLabel = formatLabel,
      sizeBytes = 5_000L,
      durationMs = durationMs,
      lastModifiedMs = lastModifiedMs,
      parentDocumentId = "root_dir",
      supportsRename = true,
    )
  }

  @Test
  fun `1 two-number swap 001 and 002 executes cleanly via two-stage SAF without collision`() = runBlocking {
    provider.addDocument("doc_1", "Dokumentasi_001.mp4", "video/mp4")
    provider.addDocument("doc_2", "Dokumentasi_002.mp4", "video/mp4")

    val v1 = buildVideoItem("doc_1", "Dokumentasi_001.mp4")
    val v2 = buildVideoItem("doc_2", "Dokumentasi_002.mp4")
    val tag = (tagRepo.createTag("Dokumentasi") as TagMutationResult.Success).tag
    tagRepo.assignTagToVideos(tag.id, treeUriString, listOf(v1, v2))

    // Desired order: swap v2 -> 001, v1 -> 002
    val plan = RenameNumberingEngine.buildSequentialRenumberPlan(
      tagName = tag.name,
      orderedVideos = listOf(v2, v1),
      siblingDocsByParent = mapOf("root_dir" to scanner.querySiblingDocumentsWithIds(treeUri, "root_dir")),
      batchToken = "swap1",
    )
    assertTrue(plan.conflicts.isEmpty())
    assertEquals(2, plan.changedCount)

    val coordinator = TwoStageRenumberCoordinator(
      videoScanner = scanner,
      tagStore = tagRepo,
      thumbnailLoader = thumbLoader,
      preferencesStore = prefsRepo,
      ioDispatcher = Dispatchers.Unconfined,
    )
    val outcome = coordinator.execute(
      treeUri = treeUri,
      treeUriString = treeUriString,
      folderDisplayName = "Movies",
      tag = tag,
      planItems = plan.items,
      onProgress = { _, _, _, _ -> },
    )

    val completed = outcome.flowState as RenumberFlowState.Completed
    assertNull(completed.abortedReason)
    assertEquals(2, completed.successCount)
    assertEquals(0, completed.failedCount)

    // Verify original doc_2 is now Dokumentasi_001.mp4 and original doc_1 is Dokumentasi_002.mp4
    val doc2Updated = outcome.updatedVideosByOriginalUri[v2.uriString]!!
    val doc1Updated = outcome.updatedVideosByOriginalUri[v1.uriString]!!
    assertEquals("Dokumentasi_001.mp4", doc2Updated.name)
    assertEquals("Dokumentasi_002.mp4", doc1Updated.name)
    assertTrue(provider.hasFileNamed("Dokumentasi_001.mp4"))
    assertTrue(provider.hasFileNamed("Dokumentasi_002.mp4"))
    assertEquals(0, provider.tempFilesCount())

    // Verify rename history logged two-stage final successes cleanly
    val history = tagRepo.getSuccessfulRenameHistoryForTag(treeUriString, tag.id)
    assertEquals(2, history.size)
  }

  @Test
  fun `2 multi-video cyclic permutation with mixed extensions skips unchanged 001 and leaves external files untouched`() =
    runBlocking {
      provider.addDocument("d1", "Tutorial_001.mp4", "video/mp4")
      provider.addDocument("d2", "Tutorial_002.mkv", "video/x-matroska")
      provider.addDocument("d3", "Tutorial_003.mov", "video/quicktime")
      provider.addDocument("d4", "Tutorial_004.mp4", "video/mp4")
      provider.addDocument("d_ext", "Vlog_Lain_001.mp4", "video/mp4")

      val v1 = buildVideoItem("d1", "Tutorial_001.mp4", "video/mp4", "MP4")
      val v2 = buildVideoItem("d2", "Tutorial_002.mkv", "video/x-matroska", "MKV")
      val v3 = buildVideoItem("d3", "Tutorial_003.mov", "video/quicktime", "MOV")
      val v4 = buildVideoItem("d4", "Tutorial_004.mp4", "video/mp4", "MP4")

      val tag = (tagRepo.createTag("Tutorial") as TagMutationResult.Success).tag
      tagRepo.assignTagToVideos(tag.id, treeUriString, listOf(v1, v4, v2, v3))

      val plan = RenameNumberingEngine.buildSequentialRenumberPlan(
        tagName = tag.name,
        orderedVideos = listOf(v1, v4, v2, v3),
        siblingDocsByParent = mapOf("root_dir" to scanner.querySiblingDocumentsWithIds(treeUri, "root_dir")),
        batchToken = "cyc",
      )
      assertTrue(plan.conflicts.isEmpty())
      // v1 stays Tutorial_001.mp4 (hasChange == false), v4->002.mp4, v2->003.mkv, v3->004.mov
      assertFalse(plan.items[0].hasChange)
      assertEquals(3, plan.changedCount)

      val coordinator = TwoStageRenumberCoordinator(
        videoScanner = scanner,
        tagStore = tagRepo,
        thumbnailLoader = thumbLoader,
        preferencesStore = prefsRepo,
        ioDispatcher = Dispatchers.Unconfined,
      )
      val outcome = coordinator.execute(
        treeUri = treeUri,
        treeUriString = treeUriString,
        folderDisplayName = "Movies",
        tag = tag,
        planItems = plan.items,
        onProgress = { _, _, _, _ -> },
      )

      val completed = outcome.flowState as RenumberFlowState.Completed
      assertNull(completed.abortedReason)
      assertEquals(3, completed.successCount)
      assertEquals(0, completed.failedCount)

      // d1 was NOT touched physically
      assertFalse(outcome.updatedVideosByOriginalUri.containsKey(v1.uriString))
      assertEquals("Tutorial_001.mp4", provider.nameForDocId("d1"))
      // Extensions preserved accurately across swapped positions
      assertEquals("Tutorial_002.mp4", outcome.updatedVideosByOriginalUri[v4.uriString]!!.name)
      assertEquals("Tutorial_003.mkv", outcome.updatedVideosByOriginalUri[v2.uriString]!!.name)
      assertEquals("Tutorial_004.mov", outcome.updatedVideosByOriginalUri[v3.uriString]!!.name)
      // External untagged file completely untouched
      assertEquals("Vlog_Lain_001.mp4", provider.nameForDocId("d_ext"))
    }

  @Test
  fun `3 external conflict blocks renumber before Stage A and creates zero temporary files`() = runBlocking {
    provider.addDocument("d1", "Clip_A.mp4", "video/mp4")
    provider.addDocument("d2", "Clip_B.mp4", "video/mp4")
    // Unrelated external file already holds target name Tutorial_002.mp4
    provider.addDocument("d_other", "Tutorial_002.mp4", "video/mp4")

    val v1 = buildVideoItem("d1", "Clip_A.mp4")
    val v2 = buildVideoItem("d2", "Clip_B.mp4")
    val tag = (tagRepo.createTag("Tutorial") as TagMutationResult.Success).tag
    tagRepo.assignTagToVideos(tag.id, treeUriString, listOf(v1, v2))

    val plan = RenameNumberingEngine.buildSequentialRenumberPlan(
      tagName = tag.name,
      orderedVideos = listOf(v1, v2),
      siblingDocsByParent = mapOf("root_dir" to scanner.querySiblingDocumentsWithIds(treeUri, "root_dir")),
      batchToken = "extconf",
    )
    assertFalse(plan.conflicts.isEmpty())

    val coordinator = TwoStageRenumberCoordinator(
      videoScanner = scanner,
      tagStore = tagRepo,
      thumbnailLoader = thumbLoader,
      preferencesStore = prefsRepo,
      ioDispatcher = Dispatchers.Unconfined,
    )
    val outcome = coordinator.execute(
      treeUri = treeUri,
      treeUriString = treeUriString,
      folderDisplayName = "Movies",
      tag = tag,
      planItems = plan.items,
      onProgress = { _, _, _, _ -> },
    )

    assertTrue(outcome.flowState is RenumberFlowState.ConflictDetected)
    assertEquals(0, provider.renameCallCount)
    assertEquals(0, provider.tempFilesCount())
    assertTrue(provider.hasFileNamed("Clip_A.mp4"))
    assertTrue(provider.hasFileNamed("Clip_B.mp4"))
    assertTrue(provider.hasFileNamed("Tutorial_002.mp4"))
  }

  @Test
  fun `4 read-only SAF permission blocks renumber cleanly without altering files`() = runBlocking {
    context.contentResolver.releasePersistableUriPermission(
      treeUri,
      Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
    )
    context.contentResolver.takePersistableUriPermission(
      treeUri,
      Intent.FLAG_GRANT_READ_URI_PERMISSION,
    )

    provider.addDocument("d1", "Clip_A.mp4", "video/mp4")
    val v1 = buildVideoItem("d1", "Clip_A.mp4")
    val tag = (tagRepo.createTag("Tutorial") as TagMutationResult.Success).tag
    tagRepo.assignTagToVideos(tag.id, treeUriString, listOf(v1))

    val plan = RenameNumberingEngine.buildSequentialRenumberPlan(
      tagName = tag.name,
      orderedVideos = listOf(v1),
    )

    val coordinator = TwoStageRenumberCoordinator(
      videoScanner = scanner,
      tagStore = tagRepo,
      thumbnailLoader = thumbLoader,
      preferencesStore = prefsRepo,
      ioDispatcher = Dispatchers.Unconfined,
    )
    val outcome = coordinator.execute(
      treeUri = treeUri,
      treeUriString = treeUriString,
      folderDisplayName = "Movies",
      tag = tag,
      planItems = plan.items,
      onProgress = { _, _, _, _ -> },
    )

    assertTrue(outcome.flowState is RenumberFlowState.WritePermissionRequired)
    assertTrue(provider.hasFileNamed("Clip_A.mp4"))
  }

  @Test
  fun `5 mid-Stage-A failure rolls back temp files to original names without deleting files`() = runBlocking {
    provider.addDocument("d1", "Praktik_002.mp4", "video/mp4")
    provider.addDocument("d2", "Praktik_001.mp4", "video/mp4")

    // Fail on the 2nd SAF rename call (during Stage A for d2)
    provider.failOnRenameCallNumber = 2

    val v1 = buildVideoItem("d1", "Praktik_002.mp4")
    val v2 = buildVideoItem("d2", "Praktik_001.mp4")
    val tag = (tagRepo.createTag("Praktik") as TagMutationResult.Success).tag
    tagRepo.assignTagToVideos(tag.id, treeUriString, listOf(v1, v2))

    val plan = RenameNumberingEngine.buildSequentialRenumberPlan(
      tagName = tag.name,
      orderedVideos = listOf(v1, v2),
      siblingDocsByParent = mapOf("root_dir" to scanner.querySiblingDocumentsWithIds(treeUri, "root_dir")),
      batchToken = "failA",
    )

    val coordinator = TwoStageRenumberCoordinator(
      videoScanner = scanner,
      tagStore = tagRepo,
      thumbnailLoader = thumbLoader,
      preferencesStore = prefsRepo,
      ioDispatcher = Dispatchers.Unconfined,
    )
    val outcome = coordinator.execute(
      treeUri = treeUri,
      treeUriString = treeUriString,
      folderDisplayName = "Movies",
      tag = tag,
      planItems = plan.items,
      onProgress = { _, _, _, _ -> },
    )

    val completed = outcome.flowState as RenumberFlowState.Completed
    assertNotNull(completed.abortedReason)
    assertEquals(0, completed.successCount)
    assertEquals(1, completed.recoveredCount)
    assertEquals(0, completed.unrecoveredTempCount)
    assertEquals(0, provider.tempFilesCount())
    assertTrue(provider.hasFileNamed("Praktik_002.mp4"))
    assertTrue(provider.hasFileNamed("Praktik_001.mp4"))

    // Room assignments must remain valid and linked
    val assignments = tagRepo.assignmentsFlow.first()
    assertEquals(2, assignments.size)
    assertTrue(assignments.none { it.needsInspection })
  }

  @Test
  fun `6 mid-Stage-B failure handles partial finalize, safe rollback, never deletes temp files, and syncs Room URIs`() =
    runBlocking {
      // Three-way rotation: A(002)->001, B(003)->002, C(001)->003
      // Stage A = calls 1,2,3; Stage B = call 4 succeeds (A -> 001), call 5 FAILS (B -> 002)
      provider.addDocument("dA", "Doc_002.mp4", "video/mp4")
      provider.addDocument("dB", "Doc_003.mp4", "video/mp4")
      provider.addDocument("dC", "Doc_001.mp4", "video/mp4")

      provider.failOnRenameCallNumber = 5

      val vA = buildVideoItem("dA", "Doc_002.mp4")
      val vB = buildVideoItem("dB", "Doc_003.mp4")
      val vC = buildVideoItem("dC", "Doc_001.mp4")
      val tag = (tagRepo.createTag("Doc") as TagMutationResult.Success).tag
      tagRepo.assignTagToVideos(tag.id, treeUriString, listOf(vA, vB, vC))
      val originalInternalIds = tagRepo.assignmentsFlow.first().associate { it.lastKnownFileName to it.internalId }

      val plan = RenameNumberingEngine.buildSequentialRenumberPlan(
        tagName = tag.name,
        orderedVideos = listOf(vA, vB, vC),
        siblingDocsByParent = mapOf("root_dir" to scanner.querySiblingDocumentsWithIds(treeUri, "root_dir")),
        batchToken = "failB",
      )

      val coordinator = TwoStageRenumberCoordinator(
        videoScanner = scanner,
        tagStore = tagRepo,
        thumbnailLoader = thumbLoader,
        preferencesStore = prefsRepo,
        ioDispatcher = Dispatchers.Unconfined,
      )
      val outcome = coordinator.execute(
        treeUri = treeUri,
        treeUriString = treeUriString,
        folderDisplayName = "Movies",
        tag = tag,
        planItems = plan.items,
        onProgress = { _, _, _, _ -> },
      )

      val completed = outcome.flowState as RenumberFlowState.Completed
      assertNotNull(completed.abortedReason)
      assertEquals(1, completed.successCount) // vA finalized to Doc_001.mp4
      assertEquals(2, completed.failedCount)  // vB & vC not finalized
      // vB's original Doc_003.mp4 was free -> recovered (1); vC's original Doc_001.mp4 is now occupied by vA -> kept safely as temp (1)
      assertEquals(1, completed.recoveredCount)
      assertEquals(1, completed.unrecoveredTempCount)

      assertTrue(provider.hasFileNamed("Doc_001.mp4"))
      assertTrue(provider.hasFileNamed("Doc_003.mp4"))
      assertEquals(1, provider.tempFilesCount())
      // No file deleted! All 3 files exist cleanly.
      assertEquals(3, provider.documentCount())

      // Check scenario where original name WAS taken by an already-finalized Stage-B file:
      // Reset: 001->002, 002->001; Stage A succeeds (calls 1,2), Stage B succeeds call 3 (002->001), fails call 4 (001->002).
      // Now Doc_001 is taken by finalized file, so temp for second file CANNOT safely overwrite Doc_001!
      provider.clearAll()
      provider.addDocument("x1", "Kursus_002.mp4", "video/mp4")
      provider.addDocument("x2", "Kursus_001.mp4", "video/mp4")
      provider.failOnRenameCallNumber = 4

      val x1 = buildVideoItem("x1", "Kursus_002.mp4")
      val x2 = buildVideoItem("x2", "Kursus_001.mp4")
      val tag2 = (tagRepo.createTag("Kursus") as TagMutationResult.Success).tag
      tagRepo.assignTagToVideos(tag2.id, treeUriString, listOf(x1, x2))

      val plan2 = RenameNumberingEngine.buildSequentialRenumberPlan(
        tagName = tag2.name,
        orderedVideos = listOf(x1, x2),
        siblingDocsByParent = mapOf("root_dir" to scanner.querySiblingDocumentsWithIds(treeUri, "root_dir")),
        batchToken = "keepTmp",
      )
      val outcome2 = coordinator.execute(
        treeUri = treeUri,
        treeUriString = treeUriString,
        folderDisplayName = "Movies",
        tag = tag2,
        planItems = plan2.items,
        onProgress = { _, _, _, _ -> },
      )

      val completed2 = outcome2.flowState as RenumberFlowState.Completed
      assertEquals(1, completed2.successCount)
      assertEquals(1, completed2.unrecoveredTempCount) // Kept temp file rather than overwriting Kursus_001.mp4!
      assertEquals(2, provider.documentCount())
      assertTrue(provider.hasFileNamed("Kursus_001.mp4"))
      assertEquals(1, provider.tempFilesCount())

      // Room DB must point to actual verified temp URI so tag linkage & playback stay valid!
      val tag2Assignments = tagRepo.assignmentsFlow.first().filter { it.tagId == tag2.id }
      assertEquals(2, tag2Assignments.size)
      assertTrue(tag2Assignments.any { RenameNumberingEngine.isTemporaryRenumberName(it.lastKnownFileName) })

      // Check original internalIds from first test survived completely
      val tag1Assignments = tagRepo.assignmentsFlow.first().filter { it.tagId == tag.id }
      assertEquals(
        originalInternalIds.values.toSet(),
        tag1Assignments.map { it.internalId }.toSet(),
      )
    }

  @Test
  fun `7 preserve mode persists custom order across restart without changing filenames or filling gaps`() =
    runTest {
      val testDispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(testDispatcher)
      try {
        provider.addDocument("g1", "Acara_001.mp4", "video/mp4", lastModified = 100L)
        provider.addDocument("g3", "Acara_003.mp4", "video/mp4", lastModified = 300L)
        provider.addDocument("g7", "Acara_007.mp4", "video/mp4", lastModified = 700L)

        // Also verify real DataStore persists NumberingMode cleanly
        prefsRepo.saveNumberingMode(NumberingMode.SEQUENTIAL_RENUMBER)
        assertEquals(NumberingMode.SEQUENTIAL_RENUMBER, prefsRepo.preferencesFlow.first().numberingMode)
        prefsRepo.saveNumberingMode(NumberingMode.PRESERVE_NUMBER)
        assertEquals(NumberingMode.PRESERVE_NUMBER, prefsRepo.preferencesFlow.first().numberingMode)

        val scannerFromProvider = ProviderBackedVideoScanner(context, treeUri, authority, provider)
        val diskPrefs1 = DiskSharedPrefsStore(context)
        val vm1 = MainViewModel(
          preferencesStore = diskPrefs1,
          videoScanner = scannerFromProvider,
          thumbnailLoader = thumbLoader,
          tagStore = tagRepo,
          defaultDispatcher = testDispatcher,
          ioDispatcher = testDispatcher,
        )
        val job1 = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm1.uiState.collect {} }

        vm1.onFolderSelected(treeUri)
        advanceUntilIdle()

        val tag = (vm1.createTag("Acara") as TagMutationResult.Success).tag
        val allUris = vm1.uiState.value.displayedVideos.map { it.uriString }.toSet()
        vm1.applyTagToVideos(tag.id, allUris)
        advanceUntilIdle()

        // Ensure default or explicit PRESERVE_NUMBER mode
        vm1.setNumberingMode(NumberingMode.PRESERVE_NUMBER)
        advanceUntilIdle()
        assertEquals(NumberingMode.PRESERVE_NUMBER, vm1.uiState.value.numberingMode)

        // Move index 2 (Acara_007.mp4) to index 0
        vm1.selectReorderTag(tag.id)
        advanceUntilIdle()
        vm1.moveReorderItem(2, 0)
        advanceUntilIdle()
        vm1.saveCurrentReorder()
        advanceUntilIdle()

        // Non-physical sort options must NEVER touch physical filenames
        vm1.selectReorderSortOption(ReorderSortOption.DATE)
        advanceUntilIdle()
        vm1.selectReorderSortOption(ReorderSortOption.MANUAL)
        advanceUntilIdle()

        assertTrue(provider.hasFileNamed("Acara_001.mp4"))
        assertTrue(provider.hasFileNamed("Acara_003.mp4"))
        assertTrue(provider.hasFileNamed("Acara_007.mp4"))
        job1.cancel()

        // Close & reopen Room DB + recreate PreferencesStore & ViewModel to prove order survives restart
        db.close()
        val reopenedDb = Room.databaseBuilder(context, LishDatabase::class.java, dbName)
          .addMigrations(LishDatabase.MIGRATION_1_2, LishDatabase.MIGRATION_2_3)
          .allowMainThreadQueries()
          .build()
        db = reopenedDb
        val reopenedTagRepo = RoomTagRepository(reopenedDb.tagDao())
        val diskPrefs2 = DiskSharedPrefsStore(context)

        val vm2 = MainViewModel(
          preferencesStore = diskPrefs2,
          videoScanner = scannerFromProvider,
          thumbnailLoader = thumbLoader,
          tagStore = reopenedTagRepo,
          defaultDispatcher = testDispatcher,
          ioDispatcher = testDispatcher,
        )
        val job2 = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm2.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(NumberingMode.PRESERVE_NUMBER, vm2.uiState.value.numberingMode)
        assertEquals(
          listOf("Acara_007.mp4", "Acara_001.mp4", "Acara_003.mp4"),
          vm2.uiState.value.reorderVideos.map { it.name },
        )
        job2.cancel()
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `8 post-renumber physical URI remains valid for ExoPlayer MediaItem and SAF inspection`() = runBlocking {
    provider.addDocument("p1", "Vlog_002.mp4", "video/mp4")
    provider.addDocument("p2", "Vlog_001.mp4", "video/mp4")

    val v1 = buildVideoItem("p1", "Vlog_002.mp4")
    val v2 = buildVideoItem("p2", "Vlog_001.mp4")
    val tag = (tagRepo.createTag("Vlog") as TagMutationResult.Success).tag
    tagRepo.assignTagToVideos(tag.id, treeUriString, listOf(v1, v2))

    val plan = RenameNumberingEngine.buildSequentialRenumberPlan(
      tagName = tag.name,
      orderedVideos = listOf(v1, v2),
      siblingDocsByParent = mapOf("root_dir" to scanner.querySiblingDocumentsWithIds(treeUri, "root_dir")),
      batchToken = "play",
    )

    val coordinator = TwoStageRenumberCoordinator(
      videoScanner = scanner,
      tagStore = tagRepo,
      thumbnailLoader = thumbLoader,
      preferencesStore = prefsRepo,
      ioDispatcher = Dispatchers.Unconfined,
    )
    val outcome = coordinator.execute(
      treeUri = treeUri,
      treeUriString = treeUriString,
      folderDisplayName = "Movies",
      tag = tag,
      planItems = plan.items,
      onProgress = { _, _, _, _ -> },
    )
    assertNull((outcome.flowState as RenumberFlowState.Completed).abortedReason)

    val renamedV1 = outcome.updatedVideosByOriginalUri[v1.uriString]!!
    assertEquals("Vlog_001.mp4", renamedV1.name)

    // Verify SAF resolver still resolves the new URI and displays Vlog_001.mp4
    val check = scanner.verifyDocumentForRename(treeUri, renamedV1)
    assertTrue(check is com.example.data.SafDocumentCheckResult.Ready)
    assertEquals("Vlog_001.mp4", (check as com.example.data.SafDocumentCheckResult.Ready).currentDisplayName)

    // Verify ExoPlayer accepts the updated post-renumber content:// URI cleanly
    val player = ExoPlayer.Builder(context).build()
    try {
      player.setMediaItem(MediaItem.fromUri(Uri.parse(renamedV1.uriString)))
      player.prepare()
      assertEquals(Uri.parse(renamedV1.uriString), player.currentMediaItem?.localConfiguration?.uri)
    } finally {
      player.release()
    }
  }
}

private class ProviderBackedVideoScanner(
  context: Context,
  private val treeUri: Uri,
  private val authority: String,
  private val provider: FakePhase4DocumentsProvider,
) : VideoScanner {
  private val delegate = SafVideoScannerRepository(context)

  override fun hasPersistedReadPermission(treeUri: Uri): Boolean = delegate.hasPersistedReadPermission(treeUri)
  override fun hasPersistedWritePermission(treeUri: Uri): Boolean = delegate.hasPersistedWritePermission(treeUri)
  override fun takePersistableReadPermission(treeUri: Uri): Boolean = delegate.takePersistableReadPermission(treeUri)
  override fun takePersistableReadWritePermission(treeUri: Uri): Boolean = delegate.takePersistableReadWritePermission(treeUri)
  override fun resolveFolderName(treeUri: Uri): String = "Movies"

  override fun scanFolder(treeUri: Uri): Flow<ScanEvent> {
    val items = provider.snapshotDocs().map { doc ->
      VideoItem(
        uriString = DocumentsContract.buildDocumentUriUsingTree(treeUri, doc.docId).toString(),
        documentId = doc.docId,
        name = doc.name,
        relativeFolder = "",
        mimeType = doc.mimeType,
        formatLabel = doc.name.substringAfterLast('.', "MP4").uppercase(),
        sizeBytes = 5_000L,
        durationMs = 10_000L,
        lastModifiedMs = doc.lastModified,
        parentDocumentId = "root_dir",
        supportsRename = true,
      )
    }
    return kotlinx.coroutines.flow.flowOf(ScanEvent.Progress(items.size), ScanEvent.Completed(items))
  }

  override suspend fun querySiblingFileNames(treeUri: Uri, parentDocumentId: String): Set<String> =
    delegate.querySiblingFileNames(treeUri, parentDocumentId)

  override suspend fun querySiblingDocumentsWithIds(treeUri: Uri, parentDocumentId: String): List<Pair<String, String>> =
    delegate.querySiblingDocumentsWithIds(treeUri, parentDocumentId)

  override suspend fun verifyDocumentForRename(treeUri: Uri, video: VideoItem) =
    delegate.verifyDocumentForRename(treeUri, video)

  override suspend fun renameVideoDocument(treeUri: Uri, video: VideoItem, targetDisplayName: String): SafRenameResult =
    delegate.renameVideoDocument(treeUri, video, targetDisplayName)

  override fun clearDurationCache() {}
}

class FakePhase4DocumentsProvider : ContentProvider() {

  data class FakeDoc(
    val docId: String,
    var name: String,
    val mimeType: String,
    val flags: Int,
    var lastModified: Long = 1_000L,
  )

  private val docs = LinkedHashMap<String, FakeDoc>()
  var renameCallCount = 0
  var failOnRenameCallNumber: Int? = null

  fun clearAll() {
    docs.clear()
    renameCallCount = 0
    failOnRenameCallNumber = null
  }

  fun addDocument(
    docId: String,
    name: String,
    mimeType: String,
    supportsRename: Boolean = true,
    lastModified: Long = 1_000L,
  ) {
    val flags = if (supportsRename) {
      DocumentsContract.Document.FLAG_SUPPORTS_RENAME or DocumentsContract.Document.FLAG_SUPPORTS_WRITE
    } else {
      0
    }
    docs[docId] = FakeDoc(
      docId = docId,
      name = name,
      mimeType = mimeType,
      flags = flags,
      lastModified = lastModified,
    )
  }

  fun hasFileNamed(name: String): Boolean = docs.values.any { it.name.equals(name, ignoreCase = true) }

  fun nameForDocId(docId: String): String? = docs[docId]?.name

  fun tempFilesCount(): Int = docs.values.count { RenameNumberingEngine.isTemporaryRenumberName(it.name) }

  fun documentCount(): Int = docs.size

  fun snapshotDocs(): List<FakeDoc> = docs.values.toList()

  override fun onCreate(): Boolean = true

  override fun query(
    uri: Uri,
    projection: Array<out String>?,
    selection: String?,
    selectionArgs: Array<out String>?,
    sortOrder: String?,
  ): Cursor {
    val cols = projection ?: arrayOf(
      DocumentsContract.Document.COLUMN_DOCUMENT_ID,
      DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      DocumentsContract.Document.COLUMN_MIME_TYPE,
      DocumentsContract.Document.COLUMN_FLAGS,
      DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    )
    val cursor = MatrixCursor(cols)
    val path = uri.pathSegments
    if (path.contains("children")) {
      docs.values.forEach { addDocRow(cursor, cols, it) }
    } else {
      val docId = DocumentsContract.getDocumentId(uri)
      docs[docId]?.let { addDocRow(cursor, cols, it) }
    }
    return cursor
  }

  private fun addDocRow(cursor: MatrixCursor, cols: Array<out String>, doc: FakeDoc) {
    val row = Array<Any?>(cols.size) { idx ->
      when (cols[idx]) {
        DocumentsContract.Document.COLUMN_DOCUMENT_ID -> doc.docId
        DocumentsContract.Document.COLUMN_DISPLAY_NAME -> doc.name
        DocumentsContract.Document.COLUMN_MIME_TYPE -> doc.mimeType
        DocumentsContract.Document.COLUMN_FLAGS -> doc.flags
        DocumentsContract.Document.COLUMN_LAST_MODIFIED -> doc.lastModified
        DocumentsContract.Document.COLUMN_SIZE -> 5_000L
        else -> null
      }
    }
    cursor.addRow(row)
  }

  override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
    if (method == "android:renameDocument") {
      renameCallCount++
      if (failOnRenameCallNumber == renameCallCount) {
        throw IllegalStateException("Simulated SAF rename failure at call #$renameCallCount")
      }
      val targetUri = extras?.getParcelable<Uri>("uri")
      val newDisplayName = extras?.getString("_display_name").orEmpty()
      val oldDocId = targetUri?.let { DocumentsContract.getDocumentId(it) }
      val doc = oldDocId?.let { docs[it] } ?: return Bundle()
      if ((doc.flags and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) == 0) {
        throw UnsupportedOperationException("Provider does not support rename")
      }
      if (docs.values.any { it.docId != oldDocId && it.name.equals(newDisplayName, ignoreCase = true) }) {
        throw IllegalStateException("Target filename collision: $newDisplayName")
      }
      val newDocId = "${oldDocId}_r$renameCallCount"
      docs.remove(oldDocId)
      docs[newDocId] = doc.copy(docId = newDocId, name = newDisplayName, lastModified = doc.lastModified + 500L)
      val tree = DocumentsContract.buildTreeDocumentUri(targetUri.authority!!, "root_dir")
      val resultUri = DocumentsContract.buildDocumentUriUsingTree(tree, newDocId)
      return Bundle().apply {
        putParcelable("uri", resultUri)
      }
    }
    return Bundle()
  }

  override fun getType(uri: Uri): String? = null
  override fun insert(uri: Uri, values: ContentValues?): Uri? = null
  override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
  override fun update(
    uri: Uri,
    values: ContentValues?,
    selection: String?,
    selectionArgs: Array<out String>?,
  ): Int = 0
}

private class DiskSharedPrefsStore(
  context: Context,
) : PreferencesStore {
  private val prefs = context.getSharedPreferences("phase4_test_prefs", Context.MODE_PRIVATE)
  private val state = MutableStateFlow(readFromPrefs())
  override val preferencesFlow: Flow<AppPreferences> = state

  private fun readFromPrefs(): AppPreferences {
    val uri = prefs.getString("last_uri", null)
    val name = prefs.getString("last_name", null)
    val folder = if (!uri.isNullOrBlank() && !name.isNullOrBlank()) FolderInfo(uri, name) else null
    val viewMode = prefs.getString("view_mode", null)?.let { ViewMode.valueOf(it) } ?: ViewMode.GRID
    val sortField = prefs.getString("sort_field", null)?.let { SortField.valueOf(it) } ?: SortField.NAME
    val sortDir = prefs.getString("sort_dir", null)?.let { SortDirection.valueOf(it) } ?: SortDirection.ASCENDING
    val processed = prefs.getStringSet("processed", emptySet())?.toSet() ?: emptySet()
    val mode = prefs.getString("numbering_mode", null)?.let { NumberingMode.valueOf(it) }
      ?: NumberingMode.PRESERVE_NUMBER
    return AppPreferences(
      lastFolder = folder,
      viewMode = viewMode,
      sortConfig = SortConfig(sortField, sortDir),
      processedUris = processed,
      numberingMode = mode,
    )
  }

  override suspend fun saveLastFolder(treeUriString: String, displayName: String) {
    prefs.edit().putString("last_uri", treeUriString).putString("last_name", displayName).commit()
    state.value = readFromPrefs()
  }

  override suspend fun clearLastFolder() {
    prefs.edit().remove("last_uri").remove("last_name").commit()
    state.value = readFromPrefs()
  }

  override suspend fun saveViewMode(viewMode: ViewMode) {
    prefs.edit().putString("view_mode", viewMode.name).commit()
    state.value = readFromPrefs()
  }

  override suspend fun saveSortConfig(sortConfig: SortConfig) {
    prefs.edit().putString("sort_field", sortConfig.field.name).putString("sort_dir", sortConfig.direction.name).commit()
    state.value = readFromPrefs()
  }

  override suspend fun saveNumberingMode(numberingMode: NumberingMode) {
    prefs.edit().putString("numbering_mode", numberingMode.name).commit()
    state.value = readFromPrefs()
  }

  override suspend fun toggleProcessedUri(uriString: String) {
    val current = (prefs.getStringSet("processed", emptySet()) ?: emptySet()).toMutableSet()
    if (!current.add(uriString)) current.remove(uriString)
    prefs.edit().putStringSet("processed", current).commit()
    state.value = readFromPrefs()
  }

  override suspend fun migrateProcessedUri(
    oldUriString: String,
    newUriString: String,
    markNewProcessed: Boolean,
  ) {
    val current = (prefs.getStringSet("processed", emptySet()) ?: emptySet()).toMutableSet()
    val was = current.remove(oldUriString)
    if (markNewProcessed || was) current.add(newUriString)
    prefs.edit().putStringSet("processed", current).commit()
    state.value = readFromPrefs()
  }

  override suspend fun clearProcessedUris() {
    prefs.edit().remove("processed").commit()
    state.value = readFromPrefs()
  }
}
