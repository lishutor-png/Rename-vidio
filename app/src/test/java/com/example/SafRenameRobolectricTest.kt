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
import androidx.test.core.app.ApplicationProvider
import com.example.data.SafRenameFailureReason
import com.example.data.SafRenameResult
import com.example.data.SafVideoScannerRepository
import com.example.model.VideoItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SafRenameRobolectricTest {

  private lateinit var context: Context
  private lateinit var provider: FakeDocumentsContentProvider
  private lateinit var repository: SafVideoScannerRepository
  private val authority = "com.example.test.documents"
  private val treeUri = DocumentsContract.buildTreeDocumentUri(authority, "root_dir")

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    provider = Robolectric.buildContentProvider(FakeDocumentsContentProvider::class.java)
      .create(authority)
      .get()
    repository = SafVideoScannerRepository(context)
  }

  private fun grantReadWritePersistedPermission() {
    context.contentResolver.takePersistableUriPermission(
      treeUri,
      Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
    )
  }

  private fun grantReadOnlyPersistedPermission() {
    context.contentResolver.takePersistableUriPermission(
      treeUri,
      Intent.FLAG_GRANT_READ_URI_PERMISSION,
    )
  }

  @Test
  fun `renameVideoDocument executes DocumentsContract renameDocument for mp4 and mkv`() = runBlocking {
    grantReadWritePersistedPermission()
    provider.addDocument("doc_1", "VID_001.mp4", "video/mp4", supportsRename = true)
    provider.addDocument("doc_2", "CLIP_002.mkv", "video/x-matroska", supportsRename = true)

    val item1 = VideoItem(
      uriString = DocumentsContract.buildDocumentUriUsingTree(treeUri, "doc_1").toString(),
      documentId = "doc_1",
      name = "VID_001.mp4",
      relativeFolder = "",
      mimeType = "video/mp4",
      formatLabel = "MP4",
      sizeBytes = 5_000L,
      durationMs = 1_000L,
      lastModifiedMs = 100L,
      parentDocumentId = "root_dir",
      supportsRename = true,
    )
    val item2 = item1.copy(
      uriString = DocumentsContract.buildDocumentUriUsingTree(treeUri, "doc_2").toString(),
      documentId = "doc_2",
      name = "CLIP_002.mkv",
      mimeType = "video/x-matroska",
      formatLabel = "MKV",
    )

    val res1 = repository.renameVideoDocument(treeUri, item1, "Dokumentasi_001.mp4")
    assertTrue(res1 is SafRenameResult.Success)
    val s1 = res1 as SafRenameResult.Success
    assertEquals("Dokumentasi_001.mp4", s1.actualNewName)
    assertFalse(provider.hasFileNamed("VID_001.mp4"))
    assertTrue(provider.hasFileNamed("Dokumentasi_001.mp4"))

    val res2 = repository.renameVideoDocument(treeUri, item2, "Dokumentasi_002.mkv")
    assertTrue(res2 is SafRenameResult.Success)
    val s2 = res2 as SafRenameResult.Success
    assertEquals("Dokumentasi_002.mkv", s2.actualNewName)
    assertTrue(provider.hasFileNamed("Dokumentasi_002.mkv"))
  }

  @Test
  fun `renameVideoDocument refuses overwrite when conflict exists in parent folder`() = runBlocking {
    grantReadWritePersistedPermission()
    provider.addDocument("doc_1", "VID_001.mp4", "video/mp4", supportsRename = true)
    provider.addDocument("doc_existing", "Dokumentasi_001.mp4", "video/mp4", supportsRename = true)

    val item1 = VideoItem(
      uriString = DocumentsContract.buildDocumentUriUsingTree(treeUri, "doc_1").toString(),
      documentId = "doc_1",
      name = "VID_001.mp4",
      relativeFolder = "",
      mimeType = "video/mp4",
      formatLabel = "MP4",
      sizeBytes = 5_000L,
      durationMs = 1_000L,
      lastModifiedMs = 100L,
      parentDocumentId = "root_dir",
      supportsRename = true,
    )

    val result = repository.renameVideoDocument(treeUri, item1, "Dokumentasi_001.mp4")
    assertTrue(result is SafRenameResult.Failed)
    val failed = result as SafRenameResult.Failed
    assertEquals(SafRenameFailureReason.CONFLICT_EXISTS, failed.reason)
    // Original file and existing file must both remain intact
    assertTrue(provider.hasFileNamed("VID_001.mp4"))
    assertTrue(provider.hasFileNamed("Dokumentasi_001.mp4"))
  }

  @Test
  fun `renameVideoDocument rejects read-only folder permission without touching files`() = runBlocking {
    grantReadOnlyPersistedPermission()
    provider.addDocument("doc_1", "VID_001.mp4", "video/mp4", supportsRename = true)

    val item1 = VideoItem(
      uriString = DocumentsContract.buildDocumentUriUsingTree(treeUri, "doc_1").toString(),
      documentId = "doc_1",
      name = "VID_001.mp4",
      relativeFolder = "",
      mimeType = "video/mp4",
      formatLabel = "MP4",
      sizeBytes = 5_000L,
      durationMs = 1_000L,
      lastModifiedMs = 100L,
      parentDocumentId = "root_dir",
    )

    assertFalse(repository.hasPersistedWritePermission(treeUri))
    val result = repository.renameVideoDocument(treeUri, item1, "Dokumentasi_001.mp4")
    assertTrue(result is SafRenameResult.Failed)
    assertEquals(SafRenameFailureReason.WRITE_PERMISSION_DENIED, (result as SafRenameResult.Failed).reason)
    assertTrue(provider.hasFileNamed("VID_001.mp4"))
  }

  @Test
  fun `renameVideoDocument reports unsupported provider cleanly without copy-delete workaround`() = runBlocking {
    grantReadWritePersistedPermission()
    provider.addDocument("doc_ro", "cloud_video.mp4", "video/mp4", supportsRename = false)

    val item = VideoItem(
      uriString = DocumentsContract.buildDocumentUriUsingTree(treeUri, "doc_ro").toString(),
      documentId = "doc_ro",
      name = "cloud_video.mp4",
      relativeFolder = "",
      mimeType = "video/mp4",
      formatLabel = "MP4",
      sizeBytes = 5_000L,
      durationMs = 1_000L,
      lastModifiedMs = 100L,
      parentDocumentId = "root_dir",
      supportsRename = false,
    )

    val result = repository.renameVideoDocument(treeUri, item, "Dokumentasi_001.mp4")
    assertTrue(result is SafRenameResult.Failed)
    assertEquals(SafRenameFailureReason.UNSUPPORTED_BY_PROVIDER, (result as SafRenameResult.Failed).reason)
    assertTrue(provider.hasFileNamed("cloud_video.mp4"))
  }
}

class FakeDocumentsContentProvider : ContentProvider() {

  data class FakeDoc(
    val docId: String,
    var name: String,
    val mimeType: String,
    val flags: Int,
    var lastModified: Long = 1_000L,
  )

  private val docs = LinkedHashMap<String, FakeDoc>()

  fun addDocument(docId: String, name: String, mimeType: String, supportsRename: Boolean) {
    val flags = if (supportsRename) {
      DocumentsContract.Document.FLAG_SUPPORTS_RENAME or DocumentsContract.Document.FLAG_SUPPORTS_WRITE
    } else {
      0
    }
    docs[docId] = FakeDoc(docId = docId, name = name, mimeType = mimeType, flags = flags)
  }

  fun hasFileNamed(name: String): Boolean {
    return docs.values.any { it.name == name }
  }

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
      docs.values.forEach { doc -> addDocRow(cursor, cols, doc) }
    } else {
      val docId = DocumentsContract.getDocumentId(uri)
      docs[docId]?.let { doc -> addDocRow(cursor, cols, doc) }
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
      val targetUri = extras?.getParcelable<Uri>("uri")
      val newDisplayName = extras?.getString("_display_name").orEmpty()
      val oldDocId = targetUri?.let { DocumentsContract.getDocumentId(it) }
      val doc = oldDocId?.let { docs[it] } ?: return Bundle()
      if ((doc.flags and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) == 0) {
        throw UnsupportedOperationException("Provider does not support rename")
      }
      val newDocId = "renamed_${doc.docId}"
      docs.remove(oldDocId)
      docs[newDocId] = doc.copy(docId = newDocId, name = newDisplayName, lastModified = doc.lastModified + 500L)
      val treeUri = DocumentsContract.buildTreeDocumentUri(targetUri.authority!!, "root_dir")
      val resultUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, newDocId)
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
