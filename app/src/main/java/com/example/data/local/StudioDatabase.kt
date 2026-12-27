package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DiscImageEntity::class,
        BackupEntity::class,
        StagedModEntity::class,
        ModProfileEntity::class,
        BuildHistoryEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun discImageDao(): DiscImageDao
    abstract fun backupDao(): BackupDao
    abstract fun stagedModDao(): StagedModDao
    abstract fun modProfileDao(): ModProfileDao
    abstract fun buildHistoryDao(): BuildHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: StudioDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS mod_records (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sourceDiscId INTEGER NOT NULL,
                        gameId TEXT NOT NULL,
                        categoryName TEXT NOT NULL,
                        targetFstPath TEXT NOT NULL,
                        targetLabel TEXT NOT NULL,
                        originalSizeBytes INTEGER NOT NULL,
                        originalCrc32 TEXT,
                        replacementLocalPath TEXT NOT NULL,
                        replacementFileName TEXT NOT NULL,
                        replacementSizeBytes INTEGER NOT NULL,
                        replacementCrc32 TEXT NOT NULL,
                        replacementSha1 TEXT NOT NULL,
                        sizeFitsOriginalSlot INTEGER NOT NULL,
                        isAligned32Bytes INTEGER NOT NULL,
                        loopMetadataNote TEXT,
                        statusName TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS mod_profiles (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        description TEXT NOT NULL,
                        gameId TEXT NOT NULL,
                        enabledModIdsCsv TEXT NOT NULL,
                        loadOrderCsv TEXT NOT NULL,
                        isActive INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS build_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sourceDiscId INTEGER NOT NULL,
                        gameId TEXT NOT NULL,
                        outputFileName TEXT NOT NULL,
                        outputSizeBytes INTEGER NOT NULL,
                        sha256Hex TEXT NOT NULL,
                        replacedFileCount INTEGER NOT NULL,
                        totalFileCount INTEGER NOT NULL,
                        integrityValid INTEGER NOT NULL,
                        warningsSummary TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): StudioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioDatabase::class.java,
                    "defjam_studio_local.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
