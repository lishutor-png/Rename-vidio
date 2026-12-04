package com.example.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

private const val SAF_LOG_TAG = "LishSafScanner"

sealed interface SafFolderValidationResult {
  data class Valid(
    val rootDocumentId: String,
    val folderName: String,
    val hasPersistedRead: Boolean,
    val hasPersistedWrite: Boolean,
  ) : SafFolderValidationResult

  data class Invalid(
    val message: String,
  ) : SafFolderValidationResult
}

sealed interface ScanEvent {
  data class Progress(val discoveredCount: Int) : ScanEvent
  data class PartialBatch(val videos: List<VideoItem>) : ScanEvent
  data class Completed(val videos: List<VideoItem>) : ScanEvent
  data class Failed(val message: String) : ScanEvent
}

enum class SafRenameFailureReason {
  WRITE_PERMISSION_DENIED,
  UNSUPPORTED_BY_PROVIDER,
  CONFLICT_EXISTS,
  SOURCE_MISSING,
  PROVIDER_ERROR,
}

sealed interface SafRenameResult {
  data class Success(
    val newUriString: String,
    val newDocumentId: String,
    val actualNewName: String,
    val actualLastModifiedMs: Long,
  ) : SafRenameResult

  data class Failed(
    val reason: SafRenameFailureReason,
    val message: String,
  ) : SafRenameResult
}

sealed interface SafDocumentCheckResult {
  data class Ready(
    val currentDisplayName: String,
    val resolvedParentId: String,
  ) : SafDocumentCheckResult

  data class Failed(
    val reason: SafRenameFailureReason,
    val message: String,
  ) : SafDocumentCheckResult
}

sealed interface SafDeleteResult {
  data object Success : SafDeleteResult
  data class Failed(
    val reason: SafRenameFailureReason,
    val message: String,
  ) : SafDeleteResult
}

interface VideoScanner {
  fun hasPersistedReadPermission(treeUri: Uri): Boolean
  fun hasPersistedWritePermission(treeUri: Uri): Boolean
  fun takePersistableReadPermission(treeUri: Uri): Boolean
  fun takePersistableReadWritePermission(treeUri: Uri): Boolean
  fun takePersistablePermissionFromFlags(treeUri: Uri, grantedFlags: Int): Boolean {
    val wantsWrite = (grantedFlags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0
    return if (wantsWrite) {
      takePersistableReadWritePermission(treeUri)
    } else if ((grantedFlags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0) {
      takePersistableReadPermission(treeUri)
    } else {
      false
    }
  }
  suspend fun validateFolderAccess(
    treeUri: Uri,
    grantedFlags: Int? = null,
  ): SafFolderValidationResult {
    val rootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
      ?: "root"
    return SafFolderValidationResult.Valid(
      rootDocumentId = rootId,
      folderName = resolveFolderName(treeUri),
      hasPersistedRead = hasPersistedReadPermission(treeUri),
      hasPersistedWrite = hasPersistedWritePermission(treeUri),
    )
  }
  fun resolveFolderName(treeUri: Uri): String
  fun scanFolder(treeUri: Uri): Flow<ScanEvent>
  suspend fun querySiblingFileNames(treeUri: Uri, parentDocumentId: String): Set<String>
  suspend fun querySiblingDocumentsWithIds(treeUri: Uri, parentDocumentId: String): List<Pair<String, String>>
  suspend fun verifyDocumentForRename(treeUri: Uri, video: VideoItem): SafDocumentCheckResult
  suspend fun renameVideoDocument(
    treeUri: Uri,
    video: VideoItem,
    targetDisplayName: String,
  ): SafRenameResult
  suspend fun deleteVideoDocument(
    treeUri: Uri,
    video: VideoItem,
  ): SafDeleteResult = SafDeleteResult.Failed(
    reason = SafRenameFailureReason.UNSUPPORTED_BY_PROVIDER,
    message = "Penghapusan SAF belum diaktifkan pada scanner ini.",
  )
  fun clearDurationCache()
}

class SafVideoScannerRepository(
  private val context: Context,
) : VideoScanner {

  private val durationPrefs by lazy {
    context.getSharedPreferences("lish_video_duration_cache", Context.MODE_PRIVATE)
  }

  override fun hasPersistedReadPermission(treeUri: Uri): Boolean {
    return runCatching {
      context.contentResolver.persistedUriPermissions.any { permission ->
        permission.uri == treeUri && permission.isReadPermission
      }
    }.getOrDefault(false)
  }

  override fun hasPersistedWritePermission(treeUri: Uri): Boolean {
    return runCatching {
      context.contentResolver.persistedUriPermissions.any { permission ->
        permission.uri == treeUri && permission.isReadPermission && permission.isWritePermission
      }
    }.getOrDefault(false)
  }

  override fun takePersistableReadPermission(treeUri: Uri): Boolean {
    return try {
      context.contentResolver.takePersistableUriPermission(
        treeUri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
      true
    } catch (_: Throwable) {
      false
    }
  }

  override fun takePersistableReadWritePermission(treeUri: Uri): Boolean {
    return try {
      context.contentResolver.takePersistableUriPermission(
        treeUri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
      )
      true
    } catch (_: Throwable) {
      // Fallback to read-only if the storage provider does not grant persistable write access
      takePersistableReadPermission(treeUri)
      false
    }
  }

  override fun takePersistablePermissionFromFlags(treeUri: Uri, grantedFlags: Int): Boolean {
    val modeFlags = grantedFlags and (
      Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    )
    if (modeFlags == 0) {
      Log.w(SAF_LOG_TAG, "Persisted permission skipped: no READ/WRITE flag in result intent")
      return false
    }

    return try {
      context.contentResolver.takePersistableUriPermission(treeUri, modeFlags)
      Log.d(SAF_LOG_TAG, "Persisted URI permission granted for modeFlags=0x${modeFlags.toString(16)}")
      true
    } catch (se: SecurityException) {
      Log.w(
        SAF_LOG_TAG,
        "takePersistableUriPermission(modeFlags=0x${modeFlags.toString(16)}) threw SecurityException; retrying READ if granted",
      )
      val hasReadFlag = (modeFlags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
      val hadWriteFlag = (modeFlags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0
      if (hasReadFlag && hadWriteFlag) {
        takePersistableReadPermission(treeUri)
      }
      false
    } catch (t: Throwable) {
      Log.w(
        SAF_LOG_TAG,
        "takePersistableUriPermission failed: ${t.javaClass.simpleName}",
      )
      false
    }
  }

  override suspend fun validateFolderAccess(
    treeUri: Uri,
    grantedFlags: Int?,
  ): SafFolderValidationResult = withContext(Dispatchers.IO) {
    val rawUri = treeUri.toString()
    if (treeUri == Uri.EMPTY || rawUri.isBlank()) {
      Log.w(SAF_LOG_TAG, "Folder validation failed: empty URI")
      return@withContext SafFolderValidationResult.Invalid(
        "URI folder kosong atau tidak valid. Silakan pilih folder video lagi."
      )
    }

    val isTreeUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      runCatching { DocumentsContract.isTreeUri(treeUri) }.getOrDefault(false)
    } else {
      true
    }

    val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
    if (!isTreeUri || rootDocId.isNullOrBlank()) {
      Log.w(SAF_LOG_TAG, "Folder validation failed: invalid tree URI (scheme=${treeUri.scheme})")
      return@withContext SafFolderValidationResult.Invalid(
        "URI yang dipilih bukan folder SAF yang valid. Silakan pilih ulang folder."
      )
    }

    if (grantedFlags != null) {
      takePersistablePermissionFromFlags(treeUri, grantedFlags)
    } else {
      takePersistableReadWritePermission(treeUri)
    }

    val persistedRead = hasPersistedReadPermission(treeUri)
    val persistedWrite = hasPersistedWritePermission(treeUri)
    Log.d(
      SAF_LOG_TAG,
      "Permission check: persistedRead=$persistedRead, persistedWrite=$persistedWrite, authority=${treeUri.authority}",
    )

    val resolver = context.contentResolver
    val childrenUri = try {
      DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
    } catch (t: Throwable) {
      Log.w(SAF_LOG_TAG, "Failed to build child documents URI: ${t.javaClass.simpleName}")
      return@withContext SafFolderValidationResult.Invalid(
        "Penyedia dokumen tidak mendukung struktur folder SAF ini (${t.javaClass.simpleName})."
      )
    }

    val probeProjection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
    val accessOutcome: String? = try {
      val cursor = resolver.query(childrenUri, probeProjection, null, null, null)
      if (cursor == null) {
        Log.w(SAF_LOG_TAG, "Folder validation probe returned null cursor")
        "Akses folder gagal: penyedia penyimpanan tidak mengembalikan daftar isi folder."
      } else {
        cursor.use { c ->
          val childCount = runCatching { c.count }.getOrDefault(0)
          Log.d(SAF_LOG_TAG, "Folder validation probe succeeded: immediateChildCount=$childCount")
        }
        null
      }
    } catch (ce: kotlinx.coroutines.CancellationException) {
      throw ce
    } catch (se: SecurityException) {
      Log.w(SAF_LOG_TAG, "Folder validation query threw SecurityException")
      "Izin akses membaca folder ditolak oleh sistem atau penyedia penyimpanan."
    } catch (iae: IllegalArgumentException) {
      Log.w(SAF_LOG_TAG, "Folder validation query threw IllegalArgumentException")
      "URI folder tidak dapat dibaca oleh penyedia dokumen."
    } catch (t: Throwable) {
      Log.w(SAF_LOG_TAG, "Folder validation query threw ${t.javaClass.simpleName}")
      "Folder tidak dapat diakses (${t.localizedMessage ?: t.javaClass.simpleName})."
    }

    if (accessOutcome != null) {
      return@withContext SafFolderValidationResult.Invalid(accessOutcome)
    }

    val folderName = resolveFolderNameSafely(treeUri, rootDocId)
    SafFolderValidationResult.Valid(
      rootDocumentId = rootDocId,
      folderName = folderName,
      hasPersistedRead = persistedRead,
      hasPersistedWrite = persistedWrite,
    )
  }

  override fun resolveFolderName(treeUri: Uri): String {
    val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
    return resolveFolderNameSafely(treeUri, rootDocId)
  }

  private fun resolveFolderNameSafely(treeUri: Uri, rootDocId: String?): String {
    if (!rootDocId.isNullOrBlank()) {
      val queriedName = runCatching {
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        context.contentResolver.query(
          rootDocUri,
          arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
          null,
          null,
          null,
        )?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
          } else {
            null
          }
        }
      }.getOrNull()
      if (!queriedName.isNullOrBlank()) return queriedName
    }

    val docName = runCatching {
      DocumentFile.fromTreeUri(context, treeUri)?.name
    }.getOrNull()
    if (!docName.isNullOrBlank()) return docName

    if (!rootDocId.isNullOrBlank()) {
      val segment = rootDocId.substringAfterLast(':').substringAfterLast('/')
      if (segment.isNotBlank()) return segment
    }
    return "Folder Video"
  }

  override fun scanFolder(treeUri: Uri): Flow<ScanEvent> = flow {
    try {
      Log.d(SAF_LOG_TAG, "Scan started: scheme=${treeUri.scheme}, authority=${treeUri.authority}")
      val resolver = context.contentResolver
      val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
      if (rootDocId.isNullOrBlank()) {
        Log.w(SAF_LOG_TAG, "Scan aborted: invalid or empty tree document ID")
        emit(ScanEvent.Failed("Akses folder perlu diperiksa: URI folder tidak valid atau izin belum diberikan."))
        return@flow
      }

      val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        DocumentsContract.Document.COLUMN_FLAGS,
      )

      val discoveredVideos = ArrayList<VideoItem>(128)
      val seenVideoUris = HashSet<String>(128)
      val visitedDirIds = HashSet<String>()
      val folderQueue = ArrayDeque<Pair<String, String>>() // docId to relativePath
      folderQueue.add(rootDocId to "")

      var lastProgressEmit = 0
      var lastPartialEmit = 0
      var totalChildRowsRead = 0

      while (folderQueue.isNotEmpty()) {
        val (currentDirId, currentRelPath) = folderQueue.removeFirst()
        if (!visitedDirIds.add(currentDirId)) continue

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDirId)

        try {
          val cursor = resolver.query(childrenUri, projection, null, null, null)
          if (cursor == null) {
            if (currentDirId == rootDocId && discoveredVideos.isEmpty()) {
              Log.w(SAF_LOG_TAG, "Scan failed: root query returned null cursor")
              emit(ScanEvent.Failed("Akses folder gagal: penyedia dokumen mengembalikan cursor kosong."))
              return@flow
            }
            continue
          }
          cursor.use { c ->
            val idCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val flagsCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)

            while (c.moveToNext()) {
              totalChildRowsRead++
              val docId = if (idCol >= 0) runCatching { c.getString(idCol) }.getOrNull() else null
              val displayName = if (nameCol >= 0) runCatching { c.getString(nameCol) }.getOrNull() else null
              val mimeType = if (mimeCol >= 0) runCatching { c.getString(mimeCol) }.getOrNull() else null
              val sizeBytes = if (sizeCol >= 0 && !c.isNull(sizeCol)) {
                runCatching { c.getLong(sizeCol) }.getOrDefault(0L)
              } else 0L
              val lastModified = if (modCol >= 0 && !c.isNull(modCol)) {
                runCatching { c.getLong(modCol) }.getOrDefault(0L)
              } else 0L
              val docFlags = if (flagsCol >= 0 && !c.isNull(flagsCol)) {
                runCatching { c.getInt(flagsCol) }.getOrNull()
              } else null

              if (docId.isNullOrBlank() || displayName.isNullOrBlank()) continue
              if (VideoFormatValidator.isHiddenName(displayName)) continue

              if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                if (docId !in visitedDirIds) {
                  val nextRel = if (currentRelPath.isEmpty()) displayName else "$currentRelPath/$displayName"
                  folderQueue.add(docId to nextRel)
                }
              } else if (VideoFormatValidator.isSupportedVideoFile(displayName, mimeType)) {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val uriStr = docUri.toString()
                if (!seenVideoUris.add(uriStr)) continue

                val cacheKey = buildDurationCacheKey(uriStr, sizeBytes, lastModified)
                val cachedDuration = if (durationPrefs.contains(cacheKey)) {
                  durationPrefs.getLong(cacheKey, -1L).takeIf { it >= 0L }
                } else {
                  null
                }
                val supportsRename = docFlags?.let {
                  (it and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0
                } ?: true
                val initialError = if (sizeBytes <= 0L) {
                  "File video kosong (0 B) atau belum lengkap"
                } else {
                  null
                }

                discoveredVideos.add(
                  VideoItem(
                    uriString = uriStr,
                    documentId = docId,
                    name = displayName,
                    relativeFolder = currentRelPath,
                    mimeType = mimeType ?: "video/*",
                    formatLabel = VideoFormatValidator.extractFormatLabel(displayName, mimeType),
                    sizeBytes = sizeBytes,
                    durationMs = cachedDuration,
                    lastModifiedMs = lastModified,
                    parentDocumentId = currentDirId,
                    supportsRename = supportsRename,
                    loadErrorMessage = initialError,
                  )
                )

                if (discoveredVideos.size - lastProgressEmit >= 20) {
                  lastProgressEmit = discoveredVideos.size
                  emit(ScanEvent.Progress(discoveredVideos.size))
                }
                if (discoveredVideos.size - lastPartialEmit >= 30) {
                  lastPartialEmit = discoveredVideos.size
                  emit(ScanEvent.PartialBatch(discoveredVideos.toList()))
                }
              }
            }
          }
        } catch (ce: kotlinx.coroutines.CancellationException) {
          throw ce
        } catch (dirError: Throwable) {
          // If the root directory itself cannot be queried, fail cleanly; otherwise skip unreadable subfolder
          if (currentDirId == rootDocId && discoveredVideos.isEmpty()) {
            val msg = when (dirError) {
              is SecurityException -> "Akses folder perlu diperiksa: izin baca SAF ditolak."
              else -> "Akses folder bermasalah: ${dirError.localizedMessage ?: "gagal membaca daftar file"}."
            }
            emit(ScanEvent.Failed(msg))
            return@flow
          }
        }
      }

      Log.d(
        SAF_LOG_TAG,
        "Child documents read: totalRows=$totalChildRowsRead, matchedVideos=${discoveredVideos.size}, dirsVisited=${visitedDirIds.size}",
      )

      // Emit full discovered batch immediately before slower background duration inspection
      emit(ScanEvent.PartialBatch(discoveredVideos.toList()))

      // Resolve missing durations in bounded low-concurrency batches so large folders stay light on memory
      val missingIndices = discoveredVideos.indices.filter { idx ->
        val item = discoveredVideos[idx]
        item.durationMs == null && item.loadErrorMessage == null && item.sizeBytes > 0L
      }
      if (missingIndices.isNotEmpty()) {
        val semaphore = Semaphore(2)
        val prefsEditor = durationPrefs.edit()
        val batchSize = 16
        val mutableList = discoveredVideos.toMutableList()

        for (chunk in missingIndices.chunked(batchSize)) {
          val resolvedChunk = coroutineScope {
            chunk.map { index ->
              async(Dispatchers.IO) {
                semaphore.withPermit {
                  val item = mutableList[index]
                  val outcome = extractVideoDurationSafe(Uri.parse(item.uriString))
                  index to outcome
                }
              }
            }.awaitAll()
          }

          var changed = false
          for ((idx, outcome) in resolvedChunk) {
            val item = mutableList[idx]
            when (outcome) {
              is DurationExtractOutcome.Found -> {
                mutableList[idx] = item.copy(durationMs = outcome.durationMs, loadErrorMessage = null)
                val cacheKey = buildDurationCacheKey(item.uriString, item.sizeBytes, item.lastModifiedMs)
                prefsEditor.putLong(cacheKey, outcome.durationMs)
                changed = true
              }
              is DurationExtractOutcome.Failed -> {
                if (outcome.shortError != null) {
                  mutableList[idx] = item.copy(loadErrorMessage = outcome.shortError)
                  changed = true
                }
              }
              DurationExtractOutcome.EmptyOrUnknown -> Unit
            }
          }
          if (changed) {
            emit(ScanEvent.PartialBatch(mutableList.toList()))
          }
        }
        prefsEditor.apply()
        emit(ScanEvent.Completed(mutableList.toList()))
      } else {
        emit(ScanEvent.Completed(discoveredVideos.toList()))
      }
    } catch (ce: kotlinx.coroutines.CancellationException) {
      throw ce
    } catch (unexpected: Throwable) {
      emit(
        ScanEvent.Failed(
          "Akses folder perlu diperiksa: ${unexpected.localizedMessage ?: "terjadi kesalahan saat memuat folder"}"
        )
      )
    }
  }.flowOn(Dispatchers.IO)

  override suspend fun querySiblingFileNames(
    treeUri: Uri,
    parentDocumentId: String,
  ): Set<String> = withContext(Dispatchers.IO) {
    querySiblingDocumentsWithIds(treeUri, parentDocumentId).mapTo(HashSet()) { it.second }
  }

  override suspend fun querySiblingDocumentsWithIds(
    treeUri: Uri,
    parentDocumentId: String,
  ): List<Pair<String, String>> = withContext(Dispatchers.IO) {
    val resolvedParentId = parentDocumentId.ifBlank {
      runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
    }
    if (resolvedParentId.isBlank()) return@withContext emptyList()
    querySiblingDocuments(treeUri, resolvedParentId)
  }

  override suspend fun verifyDocumentForRename(
    treeUri: Uri,
    video: VideoItem,
  ): SafDocumentCheckResult = withContext(Dispatchers.IO) {
    if (!hasPersistedWritePermission(treeUri)) {
      return@withContext SafDocumentCheckResult.Failed(
        reason = SafRenameFailureReason.WRITE_PERMISSION_DENIED,
        message = "Izin tulis SAF untuk folder tidak tersedia.",
      )
    }

    val resolver = context.contentResolver
    val sourceUri = Uri.parse(video.uriString)
    var currentDisplayName: String? = null
    var supportsRenameFlag: Boolean? = null

    val queryError = runCatching {
      resolver.query(
        sourceUri,
        arrayOf(
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_FLAGS,
        ),
        null,
        null,
        null,
      )?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          val flagsCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
          currentDisplayName = if (nameCol >= 0) cursor.getString(nameCol) else null
          if (flagsCol >= 0 && !cursor.isNull(flagsCol)) {
            val flags = cursor.getInt(flagsCol)
            supportsRenameFlag = (flags and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0
          }
        }
      }
    }.exceptionOrNull()

    if (queryError is SecurityException) {
      return@withContext SafDocumentCheckResult.Failed(
        reason = SafRenameFailureReason.WRITE_PERMISSION_DENIED,
        message = "Akses ditolak saat memeriksa file \"${video.name}\".",
      )
    }

    val resolvedName = currentDisplayName
      ?: return@withContext SafDocumentCheckResult.Failed(
        reason = SafRenameFailureReason.SOURCE_MISSING,
        message = "File sumber \"${video.name}\" tidak ditemukan lagi di penyimpanan.",
      )

    val canRenameLive = supportsRenameFlag ?: video.supportsRename
    if (!canRenameLive) {
      return@withContext SafDocumentCheckResult.Failed(
        reason = SafRenameFailureReason.UNSUPPORTED_BY_PROVIDER,
        message = "Penyedia penyimpanan tidak mendukung rename langsung SAF untuk \"${video.name}\".",
      )
    }

    val resolvedParentId = video.parentDocumentId.ifBlank {
      runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
    }
    SafDocumentCheckResult.Ready(
      currentDisplayName = resolvedName,
      resolvedParentId = resolvedParentId,
    )
  }

  override suspend fun renameVideoDocument(
    treeUri: Uri,
    video: VideoItem,
    targetDisplayName: String,
  ): SafRenameResult = withContext(Dispatchers.IO) {
    if (!hasPersistedWritePermission(treeUri)) {
      return@withContext SafRenameResult.Failed(
        reason = SafRenameFailureReason.WRITE_PERMISSION_DENIED,
        message = "Izin tulis SAF untuk folder tidak tersedia. Silakan pilih ulang folder melalui GANTI FOLDER.",
      )
    }

    val resolver = context.contentResolver
    val sourceUri = Uri.parse(video.uriString)

    // 1. Verify source document still exists and supports rename
    var currentDisplayName: String? = null
    var supportsRenameFlag: Boolean? = null
    val queryError = runCatching {
      resolver.query(
        sourceUri,
        arrayOf(
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_FLAGS,
        ),
        null,
        null,
        null,
      )?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          val flagsCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
          currentDisplayName = if (nameCol >= 0) cursor.getString(nameCol) else null
          if (flagsCol >= 0 && !cursor.isNull(flagsCol)) {
            val flags = cursor.getInt(flagsCol)
            supportsRenameFlag = (flags and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0
          }
        }
      }
    }.exceptionOrNull()

    if (queryError is SecurityException) {
      return@withContext SafRenameResult.Failed(
        reason = SafRenameFailureReason.WRITE_PERMISSION_DENIED,
        message = "Akses ditolak saat memeriksa file \"${video.name}\".",
      )
    }

    if (currentDisplayName == null) {
      return@withContext SafRenameResult.Failed(
        reason = SafRenameFailureReason.SOURCE_MISSING,
        message = "File sumber \"${video.name}\" tidak ditemukan lagi di penyimpanan.",
      )
    }

    val canRenameLive = supportsRenameFlag ?: video.supportsRename
    if (!canRenameLive) {
      return@withContext SafRenameResult.Failed(
        reason = SafRenameFailureReason.UNSUPPORTED_BY_PROVIDER,
        message = "Penyedia penyimpanan tidak mendukung rename langsung SAF untuk \"${video.name}\".",
      )
    }

    // 2. Re-verify right before rename that no sibling file collides with targetDisplayName
    val resolvedParentId = video.parentDocumentId.ifBlank {
      runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
    }
    if (resolvedParentId.isNotBlank()) {
      val liveSiblings = querySiblingDocuments(treeUri, resolvedParentId)
      val hasCollision = liveSiblings.any { (siblingDocId, siblingName) ->
        siblingDocId != video.documentId &&
          siblingName.equals(targetDisplayName, ignoreCase = true)
      }
      if (hasCollision) {
        return@withContext SafRenameResult.Failed(
          reason = SafRenameFailureReason.CONFLICT_EXISTS,
          message = "Konflik nama file: \"$targetDisplayName\" sudah ada di folder.",
        )
      }
    }

    // 3. Execute real physical SAF rename (never copy+delete!)
    val renamedUri = try {
      DocumentsContract.renameDocument(resolver, sourceUri, targetDisplayName)
    } catch (_: SecurityException) {
      return@withContext SafRenameResult.Failed(
        reason = SafRenameFailureReason.WRITE_PERMISSION_DENIED,
        message = "Izin tulis ditolak oleh penyedia penyimpanan saat rename \"${video.name}\".",
      )
    } catch (_: UnsupportedOperationException) {
      return@withContext SafRenameResult.Failed(
        reason = SafRenameFailureReason.UNSUPPORTED_BY_PROVIDER,
        message = "Penyedia penyimpanan tidak mendukung operasi rename SAF untuk \"${video.name}\".",
      )
    } catch (_: FileNotFoundException) {
      return@withContext SafRenameResult.Failed(
        reason = SafRenameFailureReason.SOURCE_MISSING,
        message = "File \"${video.name}\" tidak ditemukan saat rename.",
      )
    } catch (e: Exception) {
      return@withContext SafRenameResult.Failed(
        reason = SafRenameFailureReason.PROVIDER_ERROR,
        message = e.localizedMessage ?: "Gagal mengganti nama \"${video.name}\" melalui SAF.",
      )
    }

    if (renamedUri == null) {
      return@withContext SafRenameResult.Failed(
        reason = SafRenameFailureReason.PROVIDER_ERROR,
        message = "Sistem penyimpanan gagal mengganti nama \"${video.name}\" (mengembalikan null).",
      )
    }

    // 4. Verify the actual post-rename URI and DISPLAY_NAME from SAF
    var verifiedDocId: String? = null
    var verifiedName: String? = null
    var verifiedLastMod: Long = video.lastModifiedMs

    runCatching {
      resolver.query(
        renamedUri,
        arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        ),
        null,
        null,
        null,
      )?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
          val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
          if (idCol >= 0) verifiedDocId = cursor.getString(idCol)
          if (nameCol >= 0) verifiedName = cursor.getString(nameCol)
          if (modCol >= 0 && !cursor.isNull(modCol)) verifiedLastMod = cursor.getLong(modCol)
        }
      }
    }

    if (verifiedName.isNullOrBlank()) {
      verifiedName = DocumentFile.fromSingleUri(context, renamedUri)?.name
    }
    val finalDocId = verifiedDocId?.takeIf { it.isNotBlank() }
      ?: runCatching { DocumentsContract.getDocumentId(renamedUri) }.getOrNull()
      ?: video.documentId

    val finalName = verifiedName?.takeIf { it.isNotBlank() }
      ?: return@withContext SafRenameResult.Failed(
        reason = SafRenameFailureReason.PROVIDER_ERROR,
        message = "Nama file baru tidak dapat diverifikasi di penyimpanan setelah rename.",
      )

    if (currentDisplayName != targetDisplayName && finalName == currentDisplayName) {
      return@withContext SafRenameResult.Failed(
        reason = SafRenameFailureReason.PROVIDER_ERROR,
        message = "Penyedia penyimpanan mempertahankan nama lama \"$currentDisplayName\".",
      )
    }

    migrateDurationCache(
      oldUriString = video.uriString,
      newUriString = renamedUri.toString(),
      sizeBytes = video.sizeBytes,
      oldLastModifiedMs = video.lastModifiedMs,
      newLastModifiedMs = verifiedLastMod,
    )

    SafRenameResult.Success(
      newUriString = renamedUri.toString(),
      newDocumentId = finalDocId,
      actualNewName = finalName,
      actualLastModifiedMs = verifiedLastMod,
    )
  }

  override suspend fun deleteVideoDocument(
    treeUri: Uri,
    video: VideoItem,
  ): SafDeleteResult = withContext(Dispatchers.IO) {
    if (!hasPersistedWritePermission(treeUri)) {
      return@withContext SafDeleteResult.Failed(
        reason = SafRenameFailureReason.WRITE_PERMISSION_DENIED,
        message = "Izin tulis SAF untuk folder tidak tersedia. Pilih ulang folder agar file dapat dihapus.",
      )
    }

    val resolver = context.contentResolver
    val sourceUri = Uri.parse(video.uriString)
    var currentDisplayName: String? = null
    var supportsDeleteFlag: Boolean? = null

    val queryError = runCatching {
      resolver.query(
        sourceUri,
        arrayOf(
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_FLAGS,
        ),
        null,
        null,
        null,
      )?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          val flagsCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
          currentDisplayName = if (nameCol >= 0) cursor.getString(nameCol) else null
          if (flagsCol >= 0 && !cursor.isNull(flagsCol)) {
            val flags = cursor.getInt(flagsCol)
            supportsDeleteFlag = (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0
          }
        }
      }
    }.exceptionOrNull()

    if (queryError is SecurityException) {
      return@withContext SafDeleteResult.Failed(
        reason = SafRenameFailureReason.WRITE_PERMISSION_DENIED,
        message = "Akses ditolak saat memeriksa file \"${video.name}\".",
      )
    }

    if (currentDisplayName == null) {
      return@withContext SafDeleteResult.Failed(
        reason = SafRenameFailureReason.SOURCE_MISSING,
        message = "File \"${video.name}\" tidak ditemukan lagi di penyimpanan.",
      )
    }

    if (supportsDeleteFlag == false) {
      return@withContext SafDeleteResult.Failed(
        reason = SafRenameFailureReason.UNSUPPORTED_BY_PROVIDER,
        message = "Penyedia penyimpanan tidak mengizinkan penghapusan langsung SAF untuk \"${video.name}\".",
      )
    }

    val deleted = try {
      DocumentsContract.deleteDocument(resolver, sourceUri)
    } catch (_: SecurityException) {
      return@withContext SafDeleteResult.Failed(
        reason = SafRenameFailureReason.WRITE_PERMISSION_DENIED,
        message = "Izin hapus ditolak oleh penyedia penyimpanan untuk \"${video.name}\".",
      )
    } catch (_: UnsupportedOperationException) {
      return@withContext SafDeleteResult.Failed(
        reason = SafRenameFailureReason.UNSUPPORTED_BY_PROVIDER,
        message = "Penyedia penyimpanan tidak mendukung operasi hapus SAF untuk \"${video.name}\".",
      )
    } catch (_: FileNotFoundException) {
      return@withContext SafDeleteResult.Failed(
        reason = SafRenameFailureReason.SOURCE_MISSING,
        message = "File \"${video.name}\" sudah tidak ditemukan saat proses hapus.",
      )
    } catch (e: Exception) {
      return@withContext SafDeleteResult.Failed(
        reason = SafRenameFailureReason.PROVIDER_ERROR,
        message = e.localizedMessage ?: "Gagal menghapus \"${video.name}\" melalui SAF.",
      )
    }

    if (!deleted) {
      return@withContext SafDeleteResult.Failed(
        reason = SafRenameFailureReason.PROVIDER_ERROR,
        message = "Penyedia penyimpanan gagal menghapus file \"${video.name}\" (mengembalikan false).",
      )
    }

    // Verify physical absence in SAF before returning success
    val stillExists = runCatching {
      resolver.query(
        sourceUri,
        arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
        null,
        null,
        null,
      )?.use { cursor -> cursor.moveToFirst() } ?: false
    }.getOrDefault(false)

    if (stillExists) {
      return@withContext SafDeleteResult.Failed(
        reason = SafRenameFailureReason.PROVIDER_ERROR,
        message = "File \"${video.name}\" masih terdeteksi di penyimpanan setelah perintah hapus.",
      )
    }

    val durationKey = buildDurationCacheKey(video.uriString, video.sizeBytes, video.lastModifiedMs)
    durationPrefs.edit().remove(durationKey).apply()
    SafDeleteResult.Success
  }

  private fun querySiblingDocuments(treeUri: Uri, parentDocumentId: String): List<Pair<String, String>> {
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
    val result = ArrayList<Pair<String, String>>()
    runCatching {
      context.contentResolver.query(
        childrenUri,
        arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        ),
        null,
        null,
        null,
      )?.use { cursor ->
        val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        while (cursor.moveToNext()) {
          val docId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else ""
          val displayName = if (nameCol >= 0) cursor.getString(nameCol) else null
          if (!displayName.isNullOrBlank()) {
            result.add(docId to displayName)
          }
        }
      }
    }
    return result
  }

  private fun migrateDurationCache(
    oldUriString: String,
    newUriString: String,
    sizeBytes: Long,
    oldLastModifiedMs: Long,
    newLastModifiedMs: Long,
  ) {
    val oldKey = buildDurationCacheKey(oldUriString, sizeBytes, oldLastModifiedMs)
    if (durationPrefs.contains(oldKey)) {
      val duration = durationPrefs.getLong(oldKey, -1L)
      val editor = durationPrefs.edit().remove(oldKey)
      if (duration >= 0L) {
        val newKey = buildDurationCacheKey(newUriString, sizeBytes, newLastModifiedMs)
        editor.putLong(newKey, duration)
      }
      editor.apply()
    }
  }

  override fun clearDurationCache() {
    durationPrefs.edit().clear().apply()
  }

  private sealed interface DurationExtractOutcome {
    data class Found(val durationMs: Long) : DurationExtractOutcome
    data class Failed(val shortError: String?) : DurationExtractOutcome
    data object EmptyOrUnknown : DurationExtractOutcome
  }

  private suspend fun extractVideoDurationSafe(uri: Uri): DurationExtractOutcome = withContext(Dispatchers.IO) {
    // Quickly verify descriptor readability before invoking native MediaMetadataRetriever
    val afdCheckError = try {
      val afd = context.contentResolver.openAssetFileDescriptor(uri, "r")
      if (afd == null) {
        "File video tidak dapat diakses"
      } else {
        val len = afd.length
        afd.close()
        if (len == 0L) "File video kosong (0 B)" else null
      }
    } catch (_: SecurityException) {
      "Izin baca SAF video ditolak"
    } catch (_: FileNotFoundException) {
      "File video tidak ditemukan"
    } catch (_: java.io.IOException) {
      "Gagal membuka file video"
    } catch (t: Throwable) {
      "Video tidak dapat dibaca (${t.javaClass.simpleName})"
    }

    if (afdCheckError != null) {
      return@withContext DurationExtractOutcome.Failed(afdCheckError)
    }

    val retriever = MediaMetadataRetriever()
    try {
      var dataSourceSet = false
      if (!uri.scheme.equals("file", ignoreCase = true)) {
        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        if (pfd != null) {
          pfd.use { descriptor ->
            retriever.setDataSource(descriptor.fileDescriptor)
          }
          dataSourceSet = true
        }
      }
      if (!dataSourceSet) {
        retriever.setDataSource(context, uri)
      }
      val raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
      val parsed = raw?.toLongOrNull()?.takeIf { it >= 0L }
      if (parsed != null) {
        DurationExtractOutcome.Found(parsed)
      } else {
        DurationExtractOutcome.EmptyOrUnknown
      }
    } catch (_: SecurityException) {
      DurationExtractOutcome.Failed("Izin baca video ditolak")
    } catch (_: OutOfMemoryError) {
      // Do not crash on large/4K headers; still allow item in list
      DurationExtractOutcome.EmptyOrUnknown
    } catch (_: Throwable) {
      DurationExtractOutcome.EmptyOrUnknown
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun buildDurationCacheKey(uriString: String, sizeBytes: Long, lastModifiedMs: Long): String {
    return "${uriString.hashCode()}_${sizeBytes}_$lastModifiedMs"
  }
}
