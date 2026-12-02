package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "video_tag_assignments",
  foreignKeys = [
    ForeignKey(
      entity = TagEntity::class,
      parentColumns = ["id"],
      childColumns = ["tagId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [
    Index(value = ["tagId"]),
    Index(value = ["treeUriString"]),
  ],
)
data class VideoTagAssignmentEntity(
  @PrimaryKey val videoUriString: String,
  val documentId: String,
  val treeUriString: String,
  val lastKnownFileName: String,
  val sizeBytes: Long,
  val lastModifiedMs: Long,
  val tagId: String,
  val assignedAtMs: Long,
  val needsInspection: Boolean = false,
  val internalId: String = "",
  val manualOrderIndex: Int = 0,
)
