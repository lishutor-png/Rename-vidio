package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.RoomTagRepository
import com.example.data.TagMutationResult
import com.example.data.local.LishDatabase
import com.example.model.RenameHistoryStatus
import com.example.model.VideoItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomTagPersistenceTest {

  private lateinit var context: Context
  private var dbName = "test_lish_tags.db"
  private var currentTime = 1_000_000L

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.deleteDatabase(dbName)
  }

  @After
  fun tearDown() {
    context.deleteDatabase(dbName)
  }

  private fun openDiskDb(): LishDatabase {
    return Room.databaseBuilder(context, LishDatabase::class.java, dbName)
      .addMigrations(LishDatabase.MIGRATION_1_2, LishDatabase.MIGRATION_2_3)
      .allowMainThreadQueries()
      .build()
  }

  @Test
  fun `tags and assignments persist across database close and reopen`() = runBlocking {
    val treeUri = "content://com.android.externalstorage.documents/tree/primary%3AMovies"
    val video1 = VideoItem(
      uriString = "$treeUri/document/1",
      documentId = "doc_1",
      name = "clip_original.mp4",
      relativeFolder = "",
      mimeType = "video/mp4",
      formatLabel = "MP4",
      sizeBytes = 1_000_000L,
      durationMs = 15_000L,
      lastModifiedMs = 5_000L,
    )
    val video2 = video1.copy(
      uriString = "$treeUri/document/2",
      documentId = "doc_2",
      name = "vlog_pantai.mkv",
      formatLabel = "MKV",
    )

    var createdId: String
    // Session 1: Create tag, assign to multiple videos, close DB
    val db1 = openDiskDb()
    try {
      val repo1 = RoomTagRepository(db1.tagDao(), clock = { currentTime })
      val createRes = repo1.createTag("  Travel_2026  ")
      assertTrue(createRes is TagMutationResult.Success)
      val tag = (createRes as TagMutationResult.Success).tag
      createdId = tag.id
      assertEquals("Travel_2026", tag.name)
      assertEquals(1_000_000L, tag.createdAtMs)
      assertEquals(1_000_000L, tag.updatedAtMs)

      // Duplicate rejected case-insensitively
      val dupRes = repo1.createTag("travel_2026")
      assertTrue(dupRes is TagMutationResult.ValidationError)

      // Assign to 2 videos
      repo1.assignTagToVideos(createdId, treeUri, listOf(video1, video2))
    } finally {
      db1.close()
    }

    // Session 2: Reopen DB (simulates app restart / device reboot)
    val db2 = openDiskDb()
    try {
      val repo2 = RoomTagRepository(db2.tagDao(), clock = { currentTime + 5_000L })
      val tagsAfterReopen = repo2.tagsFlow.first()
      assertEquals(1, tagsAfterReopen.size)
      val persistedTag = tagsAfterReopen.first()
      assertEquals(createdId, persistedTag.id)
      assertEquals("Travel_2026", persistedTag.name)
      assertEquals(2, persistedTag.assignedVideoCount)

      // Rename tag: ID preserved, updatedAtMs updated, file names untouched
      val renameRes = repo2.renameTag(createdId, "Liburan_Jawa")
      assertTrue(renameRes is TagMutationResult.Success)
      val renamed = (renameRes as TagMutationResult.Success).tag
      assertEquals(createdId, renamed.id)
      assertEquals("Liburan_Jawa", renamed.name)
      assertEquals(1_000_000L, renamed.createdAtMs)
      assertEquals(1_005_000L, renamed.updatedAtMs)

      val assignments = repo2.assignmentsFlow.first()
      assertEquals(2, assignments.size)
      assertEquals(
        listOf("clip_original.mp4", "vlog_pantai.mkv"),
        assignments.map { it.lastKnownFileName }.sorted(),
      )

      // Reconcile when video2 is missing: must mark needsInspection=true, NOT delete silently
      repo2.reconcileScannedFolder(treeUri, listOf(video1))
      val reconciled = repo2.assignmentsFlow.first().associateBy { it.videoUriString }
      assertEquals(2, reconciled.size)
      assertFalse(reconciled[video1.uriString]!!.needsInspection)
      assertTrue(reconciled[video2.uriString]!!.needsInspection)

      // Delete tag: tag removed from DB, videos themselves untouched
      repo2.deleteTag(createdId)
      assertTrue(repo2.tagsFlow.first().isEmpty())
      assertTrue(repo2.assignmentsFlow.first().isEmpty())
    } finally {
      db2.close()
    }
  }

  @Test
  fun `migration 1 to 2 preserves v1 tags and assignments and enables rename history`() = runBlocking {
    val dbFile = context.getDatabasePath(dbName)
    dbFile.parentFile?.mkdirs()

    val treeUri = "content://com.android.externalstorage.documents/tree/primary%3AMovies"
    val oldVideoUri = "$treeUri/document/vid_old"

    // Build genuine v1 SQLite database manually matching Phase 2 Room v1 schema
    val sqliteDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
    try {
      sqliteDb.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `tags` (
          `id` TEXT NOT NULL,
          `name` TEXT NOT NULL,
          `normalizedName` TEXT NOT NULL,
          `createdAtMs` INTEGER NOT NULL,
          `updatedAtMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`)
        )
        """.trimIndent()
      )
      sqliteDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_normalizedName` ON `tags` (`normalizedName`)")
      sqliteDb.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `video_tag_assignments` (
          `videoUriString` TEXT NOT NULL,
          `documentId` TEXT NOT NULL,
          `treeUriString` TEXT NOT NULL,
          `lastKnownFileName` TEXT NOT NULL,
          `sizeBytes` INTEGER NOT NULL,
          `lastModifiedMs` INTEGER NOT NULL,
          `tagId` TEXT NOT NULL,
          `assignedAtMs` INTEGER NOT NULL,
          `needsInspection` INTEGER NOT NULL,
          PRIMARY KEY(`videoUriString`),
          FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent()
      )
      sqliteDb.execSQL("CREATE INDEX IF NOT EXISTS `index_video_tag_assignments_tagId` ON `video_tag_assignments` (`tagId`)")
      sqliteDb.execSQL("CREATE INDEX IF NOT EXISTS `index_video_tag_assignments_treeUriString` ON `video_tag_assignments` (`treeUriString`)")
      sqliteDb.execSQL(
        "INSERT INTO tags (id, name, normalizedName, createdAtMs, updatedAtMs) VALUES ('tag_v1', 'Dokumentasi', 'dokumentasi', 100, 100)"
      )
      sqliteDb.execSQL(
        "INSERT INTO video_tag_assignments (videoUriString, documentId, treeUriString, lastKnownFileName, sizeBytes, lastModifiedMs, tagId, assignedAtMs, needsInspection) " +
          "VALUES ('$oldVideoUri', 'doc_old', '$treeUri', 'VID_001.mp4', 2048, 500, 'tag_v1', 200, 0)"
      )
      sqliteDb.version = 1
    } finally {
      sqliteDb.close()
    }

    // Open with Room v2 + MIGRATION_1_2 and verify existing data survived non-destructively
    val migratedDb = openDiskDb()
    try {
      val repo = RoomTagRepository(migratedDb.tagDao(), clock = { 9_000L })
      val tags = repo.tagsFlow.first()
      assertEquals(1, tags.size)
      assertEquals("Dokumentasi", tags.first().name)
      assertEquals(1, tags.first().assignedVideoCount)

      val newUri = "$treeUri/document/doc_new"
      repo.recordRenameHistory(
        oldName = "VID_001.mp4",
        newName = "Dokumentasi_001.mp4",
        oldUriString = oldVideoUri,
        newUriString = newUri,
        documentId = "doc_old",
        newDocumentId = "doc_new",
        treeUriString = treeUri,
        tagId = "tag_v1",
        tagName = "Dokumentasi",
        status = RenameHistoryStatus.SUCCESS,
      )
      repo.updateAssignmentAfterPhysicalRename(
        oldUriString = oldVideoUri,
        newUriString = newUri,
        newDocumentId = "doc_new",
        treeUriString = treeUri,
        actualNewName = "Dokumentasi_001.mp4",
        sizeBytes = 2048L,
        lastModifiedMs = 600L,
        tagId = "tag_v1",
      )

      val updatedAssignments = repo.assignmentsFlow.first()
      assertEquals(1, updatedAssignments.size)
      assertEquals(newUri, updatedAssignments.first().videoUriString)
      assertEquals("Dokumentasi_001.mp4", updatedAssignments.first().lastKnownFileName)
      assertFalse(updatedAssignments.first().needsInspection)

      val history = repo.renameHistoryFlow.first()
      assertEquals(1, history.size)
      assertEquals("VID_001.mp4", history.first().oldName)
      assertEquals("Dokumentasi_001.mp4", history.first().newName)
      assertEquals(RenameHistoryStatus.SUCCESS, history.first().status)
    } finally {
      migratedDb.close()
    }
  }

  @Test
  fun `migration 2 to 3 backfills internalId and persists manual order across close and reopen`() = runBlocking {
    val dbFile = context.getDatabasePath(dbName)
    dbFile.parentFile?.mkdirs()

    val treeUri = "content://com.android.externalstorage.documents/tree/primary%3AMovies"
    val uri1 = "$treeUri/document/vid_a"
    val uri2 = "$treeUri/document/vid_b"
    val uri3 = "$treeUri/document/vid_c"

    // Build genuine v2 SQLite database manually matching Phase 3 schema
    val sqliteDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
    try {
      sqliteDb.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `tags` (
          `id` TEXT NOT NULL,
          `name` TEXT NOT NULL,
          `normalizedName` TEXT NOT NULL,
          `createdAtMs` INTEGER NOT NULL,
          `updatedAtMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`)
        )
        """.trimIndent()
      )
      sqliteDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_normalizedName` ON `tags` (`normalizedName`)")
      sqliteDb.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `video_tag_assignments` (
          `videoUriString` TEXT NOT NULL,
          `documentId` TEXT NOT NULL,
          `treeUriString` TEXT NOT NULL,
          `lastKnownFileName` TEXT NOT NULL,
          `sizeBytes` INTEGER NOT NULL,
          `lastModifiedMs` INTEGER NOT NULL,
          `tagId` TEXT NOT NULL,
          `assignedAtMs` INTEGER NOT NULL,
          `needsInspection` INTEGER NOT NULL,
          PRIMARY KEY(`videoUriString`),
          FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent()
      )
      sqliteDb.execSQL("CREATE INDEX IF NOT EXISTS `index_video_tag_assignments_tagId` ON `video_tag_assignments` (`tagId`)")
      sqliteDb.execSQL("CREATE INDEX IF NOT EXISTS `index_video_tag_assignments_treeUriString` ON `video_tag_assignments` (`treeUriString`)")
      sqliteDb.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `rename_history` (
          `id` TEXT NOT NULL,
          `oldName` TEXT NOT NULL,
          `newName` TEXT NOT NULL,
          `oldUriString` TEXT NOT NULL,
          `newUriString` TEXT,
          `documentId` TEXT NOT NULL,
          `newDocumentId` TEXT,
          `treeUriString` TEXT NOT NULL,
          `tagId` TEXT NOT NULL,
          `tagName` TEXT NOT NULL,
          `timestampMs` INTEGER NOT NULL,
          `status` TEXT NOT NULL,
          `errorMessage` TEXT,
          PRIMARY KEY(`id`)
        )
        """.trimIndent()
      )
      sqliteDb.execSQL("CREATE INDEX IF NOT EXISTS `index_rename_history_treeUriString` ON `rename_history` (`treeUriString`)")
      sqliteDb.execSQL("CREATE INDEX IF NOT EXISTS `index_rename_history_tagId` ON `rename_history` (`tagId`)")
      sqliteDb.execSQL("CREATE INDEX IF NOT EXISTS `index_rename_history_timestampMs` ON `rename_history` (`timestampMs`)")
      sqliteDb.execSQL("INSERT INTO tags (id, name, normalizedName, createdAtMs, updatedAtMs) VALUES ('tag_doc', 'Dokumentasi', 'dokumentasi', 100, 100)")
      sqliteDb.execSQL("INSERT INTO video_tag_assignments VALUES ('$uri1', 'vid_a', '$treeUri', 'A.mp4', 1000, 100, 'tag_doc', 101, 0)")
      sqliteDb.execSQL("INSERT INTO video_tag_assignments VALUES ('$uri2', 'vid_b', '$treeUri', 'B.mp4', 1000, 100, 'tag_doc', 102, 0)")
      sqliteDb.execSQL("INSERT INTO video_tag_assignments VALUES ('$uri3', 'vid_c', '$treeUri', 'C.mp4', 1000, 100, 'tag_doc', 103, 0)")
      sqliteDb.version = 2
    } finally {
      sqliteDb.close()
    }

    val savedReorderedIds: List<String>
    val dbSession1 = openDiskDb()
    try {
      val repo1 = RoomTagRepository(dbSession1.tagDao(), clock = { 5_000L })
      val initialAssignments = repo1.assignmentsFlow.first()
      assertEquals(3, initialAssignments.size)
      assertTrue(initialAssignments.all { it.internalId.isNotBlank() })
      assertEquals(3, initialAssignments.map { it.internalId }.toSet().size)

      // Reorder C -> A -> B by stable internalId and save
      val byName = initialAssignments.associateBy { it.lastKnownFileName }
      savedReorderedIds = listOf(
        byName["C.mp4"]!!.internalId,
        byName["A.mp4"]!!.internalId,
        byName["B.mp4"]!!.internalId,
      )
      repo1.saveManualOrderForTag(treeUri, "tag_doc", savedReorderedIds)

      // Simulate physical rename of C.mp4: internalId and manualOrderIndex must survive!
      repo1.updateAssignmentAfterPhysicalRename(
        oldUriString = uri3,
        newUriString = "$treeUri/document/vid_c_renamed",
        newDocumentId = "vid_c_renamed",
        treeUriString = treeUri,
        actualNewName = "Dokumentasi_001.mp4",
        sizeBytes = 1000L,
        lastModifiedMs = 200L,
        tagId = "tag_doc",
      )
    } finally {
      dbSession1.close()
    }

    // Reopen DB (simulating closing and reopening app)
    val dbSession2 = openDiskDb()
    try {
      val repo2 = RoomTagRepository(dbSession2.tagDao(), clock = { 6_000L })
      val persisted = repo2.assignmentsFlow.first().sortedBy { it.manualOrderIndex }
      assertEquals(savedReorderedIds, persisted.map { it.internalId })
      assertEquals(
        listOf("Dokumentasi_001.mp4", "A.mp4", "B.mp4"),
        persisted.map { it.lastKnownFileName },
      )
      assertEquals(listOf(0, 1, 2), persisted.map { it.manualOrderIndex })
    } finally {
      dbSession2.close()
    }
  }
}
