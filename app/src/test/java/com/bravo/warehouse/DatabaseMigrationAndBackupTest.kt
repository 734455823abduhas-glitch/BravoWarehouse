package com.bravo.warehouse

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.bravo.warehouse.data.AppDatabase
import com.bravo.warehouse.data.BackupManager
import com.bravo.warehouse.data.DatabaseProvider
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.data.repository.DocumentRepository
import com.bravo.warehouse.data.repository.DraftLineInput
import com.bravo.warehouse.data.repository.ItemRepository
import com.bravo.warehouse.data.repository.StockMovementRepository
import com.bravo.warehouse.data.repository.WarehouseRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseMigrationAndBackupTest {

    @After
    fun cleanup() {
        DatabaseProvider.closeDatabase()
    }

    @Test
    fun migration1To2_preservesExistingDataAndAddsV2Columns() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v1_v2.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create a v1 SQLite database matching schema before MIGRATION_1_2
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `items` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `code` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `unit` TEXT NOT NULL,
                `reorderLevel` REAL NOT NULL,
                `costPrice` REAL,
                `description` TEXT NOT NULL,
                `isActive` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_items_code` ON `items` (`code`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_items_name` ON `items` (`name`)")

        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `warehouses` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `code` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `location` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `isDefault` INTEGER NOT NULL,
                `isActive` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_warehouses_code` ON `warehouses` (`code`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_warehouses_name` ON `warehouses` (`name`)")

        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `documents` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `documentNumber` TEXT NOT NULL,
                `documentType` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `warehouseId` INTEGER NOT NULL,
                `destinationWarehouseId` INTEGER,
                `referenceDocumentId` INTEGER,
                `partyName` TEXT NOT NULL,
                `department` TEXT NOT NULL,
                `invoiceNumber` TEXT NOT NULL,
                `notes` TEXT NOT NULL,
                `documentDate` INTEGER NOT NULL,
                `createdBy` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `approvedAt` INTEGER,
                `cancelledAt` INTEGER,
                FOREIGN KEY(`warehouseId`) REFERENCES `warehouses`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                FOREIGN KEY(`destinationWarehouseId`) REFERENCES `warehouses`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                FOREIGN KEY(`referenceDocumentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_documents_documentNumber` ON `documents` (`documentNumber`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_documentType` ON `documents` (`documentType`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_status` ON `documents` (`status`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_warehouseId` ON `documents` (`warehouseId`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_destinationWarehouseId` ON `documents` (`destinationWarehouseId`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_referenceDocumentId` ON `documents` (`referenceDocumentId`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_documentDate` ON `documents` (`documentDate`)")

        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `document_lines` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `documentId` INTEGER NOT NULL,
                `itemId` INTEGER NOT NULL,
                `quantity` REAL NOT NULL,
                `unitPrice` REAL,
                `lineTotal` REAL,
                `systemQuantity` REAL,
                `actualQuantity` REAL,
                `notes` TEXT NOT NULL,
                FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`itemId`) REFERENCES `items`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_document_lines_documentId` ON `document_lines` (`documentId`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_document_lines_itemId` ON `document_lines` (`itemId`)")

        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `stock_movements` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `documentId` INTEGER NOT NULL,
                `documentNumber` TEXT NOT NULL,
                `movementType` TEXT NOT NULL,
                `itemId` INTEGER NOT NULL,
                `warehouseId` INTEGER NOT NULL,
                `quantity` REAL NOT NULL,
                `unitCost` REAL,
                `totalCost` REAL,
                `movementDate` INTEGER NOT NULL,
                `createdBy` TEXT NOT NULL,
                `notes` TEXT NOT NULL,
                FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                FOREIGN KEY(`itemId`) REFERENCES `items`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                FOREIGN KEY(`warehouseId`) REFERENCES `warehouses`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_documentId` ON `stock_movements` (`documentId`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_documentNumber` ON `stock_movements` (`documentNumber`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_itemId` ON `stock_movements` (`itemId`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_warehouseId` ON `stock_movements` (`warehouseId`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_movementType` ON `stock_movements` (`movementType`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_movementDate` ON `stock_movements` (`movementDate`)")

        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `users` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `username` TEXT NOT NULL,
                `fullName` TEXT NOT NULL,
                `role` TEXT NOT NULL,
                `pinCode` TEXT NOT NULL,
                `canManageMasterData` INTEGER NOT NULL,
                `canApproveDocuments` INTEGER NOT NULL,
                `canCancelDocuments` INTEGER NOT NULL,
                `canExportReports` INTEGER NOT NULL,
                `canManageBackupAndSettings` INTEGER NOT NULL,
                `isActive` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_users_username` ON `users` (`username`)")

        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `audit_logs` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `action` TEXT NOT NULL,
                `entityType` TEXT NOT NULL,
                `entityId` INTEGER,
                `documentNumber` TEXT,
                `performedBy` TEXT NOT NULL,
                `details` TEXT NOT NULL,
                `timestamp` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_timestamp` ON `audit_logs` (`timestamp`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_action` ON `audit_logs` (`action`)")

        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `factory_settings` (
                `id` INTEGER NOT NULL,
                `factoryName` TEXT NOT NULL,
                `logoPath` TEXT NOT NULL,
                `dateFormat` TEXT NOT NULL,
                `timeFormat` TEXT NOT NULL,
                `activeUserId` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )

        sqlite.execSQL("INSERT INTO items VALUES (1, 'OLD-1', 'صنف قديم', 'خام', 'كجم', 10.0, 20.0, '', 1, 1000, 1000)")
        sqlite.execSQL("INSERT INTO factory_settings VALUES (1, 'مصنع براڤو القديم', '', 'dd/MM/yyyy', '24', 1)")
        sqlite.version = 1
        sqlite.close()

        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .addMigrations(DatabaseProvider.MIGRATION_1_2)
            .build()

        val preservedItem = migrated.itemDao().getById(1L)
        assertNotNull(preservedItem)
        assertEquals("OLD-1", preservedItem!!.code)

        val migratedSettings = migrated.settingsDao().getSettings()
        assertNotNull(migratedSettings)
        assertEquals("مصنع براڤو القديم", migratedSettings!!.factoryName)
        assertEquals("ج.م", migratedSettings.currencySymbol)
        assertEquals(30, migratedSettings.stagnantDaysThreshold)

        migrated.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun backupExportAndRestore_preservesDataAndRejectsInvalidZip() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        val db = DatabaseProvider.getDatabase(context)

        val itemRepo = ItemRepository(db)
        val whRepo = WarehouseRepository(db)
        val docRepo = DocumentRepository(db)
        val moveRepo = StockMovementRepository(db)

        val itemId = itemRepo.saveItem(0L, "BKP-1", "قالب بلاستيك", "قوالب", "وحدة", 5.0, 100.0, "", "مدير")
        val whId = whRepo.saveWarehouse(0L, "WH-BKP", "مخزن النسخ", "", "", true, "مدير")
        val supId = docRepo.saveDraft(
            documentNumber = "SUP-BKP-1",
            documentType = DocumentType.SUPPLY,
            warehouseId = whId,
            partyName = "مورد النسخ",
            lines = listOf(DraftLineInput(itemId, 25.0, 100.0)),
            performedBy = "مدير"
        )
        docRepo.approveDocument(supId, "مدير")
        assertEquals(25.0, moveRepo.getBalance(itemId, whId), 0.0001)

        val backupFile = File(context.cacheDir, "test_backup.zip")
        if (backupFile.exists()) backupFile.delete()
        BackupManager.exportBackup(context, Uri.fromFile(backupFile), "مدير")
        assertTrue(backupFile.exists() && backupFile.length() > 0L)

        // Add extra post-backup data that should disappear after restore
        val dbAfterBackup = DatabaseProvider.getDatabase(context)
        val extraItem = ItemRepository(dbAfterBackup).saveItem(
            0L, "EXTRA-1", "صنف بعد النسخ", "خام", "كجم", 0.0, null, "", "مدير"
        )
        assertNotNull(dbAfterBackup.itemDao().getById(extraItem))

        // Restore backup
        BackupManager.importBackup(context, Uri.fromFile(backupFile), "مدير")
        val restoredDb = DatabaseProvider.getDatabase(context)
        assertEquals("BKP-1", restoredDb.itemDao().getById(itemId)?.code)
        assertEquals(null, restoredDb.itemDao().getById(extraItem))
        assertEquals(25.0, StockMovementRepository(restoredDb).getBalance(itemId, whId), 0.0001)

        // Reject invalid non-ZIP file safely without corrupting DB
        val badFile = File(context.cacheDir, "corrupt_backup.zip").apply {
            writeText("not-a-zip-file")
        }
        var invalidRejected = false
        try {
            BackupManager.importBackup(context, Uri.fromFile(badFile), "مدير")
        } catch (_: Exception) {
            invalidRejected = true
        }
        assertTrue(invalidRejected)
        assertEquals("BKP-1", DatabaseProvider.getDatabase(context).itemDao().getById(itemId)?.code)

        backupFile.delete()
        badFile.delete()
        DatabaseProvider.closeDatabase()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
    }
}
