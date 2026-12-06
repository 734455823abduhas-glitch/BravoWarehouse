package com.bravo.warehouse.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseProvider {

    /**
     * Tries to cleanly migrate v1 schema (without cancelReason / currencySymbol / stagnantDaysThreshold)
     * to v2 schema while preserving all user data.
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE documents ADD COLUMN cancelReason TEXT NOT NULL DEFAULT ''"
            )
            db.execSQL(
                "ALTER TABLE factory_settings ADD COLUMN currencySymbol TEXT NOT NULL DEFAULT 'ج.م'"
            )
            db.execSQL(
                "ALTER TABLE factory_settings ADD COLUMN stagnantDaysThreshold INTEGER NOT NULL DEFAULT 30"
            )
        }
    }

    val SEED_CALLBACK = object : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            val now = System.currentTimeMillis()
            db.execSQL(
                """
                INSERT OR IGNORE INTO users (
                    id, username, fullName, role, pinCode,
                    canManageMasterData, canApproveDocuments, canCancelDocuments,
                    canExportReports, canManageBackupAndSettings, isActive, createdAt
                ) VALUES (
                    1, 'admin', 'مدير النظام', 'ADMIN', '',
                    1, 1, 1, 1, 1, 1, $now
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO factory_settings (
                    id, factoryName, logoPath, dateFormat, timeFormat,
                    currencySymbol, stagnantDaysThreshold, activeUserId
                ) VALUES (
                    1, 'مصنع براڤو برو للصناعات البلاستيكية', '', 'dd/MM/yyyy', '24',
                    'ج.م', 30, 1
                )
                """.trimIndent()
            )
        }

        override fun onOpen(db: SupportSQLiteDatabase) {
            super.onOpen(db)
            db.execSQL("PRAGMA foreign_keys = ON")
        }
    }

    @Volatile
    private var INSTANCE: AppDatabase? = null

    fun getDatabase(context: Context): AppDatabase {
        return INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                AppDatabase.DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(SEED_CALLBACK)
                .build()
                .also { INSTANCE = it }
        }
    }

    fun closeDatabase() {
        synchronized(this) {
            INSTANCE?.close()
            INSTANCE = null
        }
    }
}
