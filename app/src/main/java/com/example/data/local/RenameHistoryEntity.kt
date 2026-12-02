package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "rename_history",
  indices = [
    Index(value = ["treeUriString"]),
    Index(value = ["tagId"]),
    Index(value = ["timestampMs"]),
  ],
)
data class RenameHistoryEntity(
  @PrimaryKey val id: String,
  val oldName: String,
  val newName: String,
  val oldUriString: String,
  val newUriString: String?,
  val documentId: String,
  val newDocumentId: String?,
  val treeUriString: String,
  val tagId: String,
  val tagName: String,
  val timestampMs: Long,
  val status: String,
  val errorMessage: String? = null,
)
