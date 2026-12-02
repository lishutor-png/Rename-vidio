package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    TagEntity::class,
    VideoTagAssignmentEntity::class,
    RenameHistoryEntity::class,
  ],
  version = 3,
  exportSchema = false,
)
abstract class LishDatabase : RoomDatabase() {
  abstract fun tagDao(): TagDao

  companion object {
    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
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
        db.execSQL(
          "CREATE INDEX IF NOT EXISTS `index_rename_history_treeUriString` ON `rename_history` (`treeUriString`)"
        )
        db.execSQL(
          "CREATE INDEX IF NOT EXISTS `index_rename_history_tagId` ON `rename_history` (`tagId`)"
        )
        db.execSQL(
          "CREATE INDEX IF NOT EXISTS `index_rename_history_timestampMs` ON `rename_history` (`timestampMs`)"
        )
      }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          "ALTER TABLE `video_tag_assignments` ADD COLUMN `internalId` TEXT NOT NULL DEFAULT ''"
        )
        db.execSQL(
          "ALTER TABLE `video_tag_assignments` ADD COLUMN `manualOrderIndex` INTEGER NOT NULL DEFAULT 0"
        )
        db.execSQL(
          "UPDATE `video_tag_assignments` SET `internalId` = lower(hex(randomblob(16))) WHERE `internalId` = ''"
        )
      }
    }

    @Volatile
    private var INSTANCE: LishDatabase? = null

    fun getInstance(context: Context): LishDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          LishDatabase::class.java,
          "lish_name_vidio.db",
        )
          .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
