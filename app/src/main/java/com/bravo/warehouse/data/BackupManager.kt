package com.bravo.warehouse.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import com.bravo.warehouse.data.entity.AuditLogEntity
import com.bravo.warehouse.data.model.AuditAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupManager {

    private const val BACKUP_FORMAT = "BRAVO_WAREHOUSE_BACKUP_V2"
    private const val DB_ENTRY = AppDatabase.DATABASE_NAME
    private const val MANIFEST_ENTRY = "manifest.json"
    private const val LOGO_ENTRY = "factory_logo.png"

    private const val MAX_DATABASE_SIZE = 512L * 1024L * 1024L
    private const val MAX_MANIFEST_SIZE = 32L * 1024L
    private const val MAX_LOGO_SIZE = 16L * 1024L * 1024L

    suspend fun exportBackup(
        context: Context,
        destination: Uri,
        performedBy: String
    ) = withContext(Dispatchers.IO) {
        val db = DatabaseProvider.getDatabase(context)
        db.auditLogDao().insert(
            AuditLogEntity(
                action = AuditAction.EXPORT_BACKUP,
                entityType = "BACKUP",
                performedBy = performedBy,
                details = "إنشاء نسخة احتياطية شاملة",
                timestamp = System.currentTimeMillis()
            )
        )

        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        require(dbFile.exists()) { "ملف قاعدة البيانات غير موجود" }

        val logoFile = File(File(context.filesDir, "branding"), "factory_logo.png")
        val hasLogo = logoFile.exists() && logoFile.length() > 0L

        try {
            db.openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(TRUNCATE)")
                .use { cursor ->
                    check(cursor.moveToFirst()) { "تعذر فحص حالة قاعدة البيانات قبل النسخ" }
                    check(cursor.getInt(0) == 0) { "قاعدة البيانات مشغولة، حاول مرة أخرى" }
                }

            DatabaseProvider.closeDatabase()

            val dbSha256 = sha256Hex(dbFile)

            val outputStream = try {
                context.contentResolver.openOutputStream(destination, "wt")
            } catch (_: Exception) {
                null
            } ?: context.contentResolver.openOutputStream(destination)

            outputStream?.use { output ->
                ZipOutputStream(BufferedOutputStream(output)).use { zip ->
                    zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                    val manifest = JSONObject().apply {
                        put("format", BACKUP_FORMAT)
                        put("database_version", AppDatabase.DATABASE_VERSION)
                        put("created_at", System.currentTimeMillis())
                        put("db_sha256", dbSha256)
                        put("has_logo", hasLogo)
                    }
                    zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
                    zip.closeEntry()

                    zip.putNextEntry(ZipEntry(DB_ENTRY))
                    FileInputStream(dbFile).use { input -> input.copyTo(zip) }
                    zip.closeEntry()

                    if (hasLogo) {
                        zip.putNextEntry(ZipEntry(LOGO_ENTRY))
                        FileInputStream(logoFile).use { input -> input.copyTo(zip) }
                        zip.closeEntry()
                    }
                    zip.finish()
                }
            } ?: throw IllegalStateException("تعذر فتح مسار حفظ النسخة الاحتياطية")
        } finally {
            DatabaseProvider.getDatabase(context)
        }
    }

    suspend fun importBackup(
        context: Context,
        source: Uri,
        performedBy: String
    ) = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        val dbDir = dbFile.parentFile ?: throw IllegalStateException("تعذر تحديد مجلد قاعدة البيانات")
        if (!dbDir.exists()) check(dbDir.mkdirs()) { "تعذر إنشاء مجلد قاعدة البيانات" }

        val id = UUID.randomUUID().toString()
        val tempDb = File(dbDir, "bravo_restore_temp_$id.db")
        val rollbackDb = File(dbDir, "bravo_restore_old_$id.db")
        val walFile = File(dbFile.path + "-wal")
        val shmFile = File(dbFile.path + "-shm")
        val rollbackWal = File(dbDir, "bravo_restore_old_$id-wal")
        val rollbackShm = File(dbDir, "bravo_restore_old_$id-shm")

        val brandingDir = File(context.filesDir, "branding").apply { if (!exists()) mkdirs() }
        val logoFile = File(brandingDir, "factory_logo.png")
        val tempLogo = File(brandingDir, "factory_logo_temp_$id.png")
        val rollbackLogo = File(brandingDir, "factory_logo_old_$id.png")

        var databaseClosed = false
        var newDbInstalled = false
        var oldDbMoved = false
        var oldWalMoved = false
        var oldShmMoved = false
        var newLogoInstalled = false
        var oldLogoMoved = false
        var hasRestoredLogo = false

        try {
            context.contentResolver.openInputStream(source)?.use { raw ->
                BufferedInputStream(raw).use { input ->
                    input.mark(8)
                    val magic = ByteArray(4)
                    val readCount = input.read(magic)
                    input.reset()

                    val isZip = readCount == 4 &&
                        magic[0] == 0x50.toByte() &&
                        magic[1] == 0x4B.toByte()
                    require(isZip) { "ملف النسخة الاحتياطية يجب أن يكون بصيغة ZIP الصادرة من التطبيق" }

                    var foundManifest = false
                    var foundDb = false
                    var expectedSha256: String? = null

                    ZipInputStream(input).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            when (entry.name) {
                                MANIFEST_ENTRY -> {
                                    require(!foundManifest) { "ملف تعريف النسخة مكرر" }
                                    val manifestBytes = readLimited(zip, MAX_MANIFEST_SIZE)
                                    val manifest = JSONObject(String(manifestBytes, Charsets.UTF_8))
                                    require(manifest.optString("format") == BACKUP_FORMAT) {
                                        "صيغة النسخة الاحتياطية غير مدعومة"
                                    }
                                    val version = manifest.optInt("database_version", -1)
                                    require(version in 1..AppDatabase.DATABASE_VERSION) {
                                        "إصدار قاعدة البيانات في النسخة ($version) غير متوافق مع التطبيق"
                                    }
                                    expectedSha256 = manifest.optString("db_sha256", "").ifBlank { null }
                                    foundManifest = true
                                }

                                DB_ENTRY -> {
                                    require(!foundDb) { "النسخة تحتوي على قاعدة بيانات مكررة" }
                                    FileOutputStream(tempDb).use { out ->
                                        copyLimited(zip, out, MAX_DATABASE_SIZE)
                                        out.fd.sync()
                                    }
                                    foundDb = true
                                }

                                LOGO_ENTRY -> {
                                    FileOutputStream(tempLogo).use { out ->
                                        copyLimited(zip, out, MAX_LOGO_SIZE)
                                        out.fd.sync()
                                    }
                                    hasRestoredLogo = true
                                }
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }

                    require(foundManifest) { "ملف تعريف النسخة غير موجود" }
                    require(foundDb) { "النسخة لا تحتوي على قاعدة البيانات" }

                    expectedSha256?.let { expected ->
                        val actual = sha256Hex(tempDb)
                        require(actual.equals(expected, ignoreCase = true)) {
                            "فشل التحقق من سلامة ملف النسخة الاحتياطية (تلف أو تعديل في البيانات)"
                        }
                    }
                }
            } ?: throw IllegalStateException("تعذر فتح ملف النسخة الاحتياطية")

            validateBackupDatabase(context, tempDb)

            DatabaseProvider.closeDatabase()
            databaseClosed = true

            if (dbFile.exists()) {
                check(dbFile.renameTo(rollbackDb)) { "تعذر نسخ قاعدة البيانات الحالية احتياطياً" }
                oldDbMoved = true
            }
            if (walFile.exists()) {
                check(walFile.renameTo(rollbackWal)) { "تعذر نقل ملف WAL الحالي" }
                oldWalMoved = true
            }
            if (shmFile.exists()) {
                check(shmFile.renameTo(rollbackShm)) { "تعذر نقل ملف SHM الحالي" }
                oldShmMoved = true
            }

            check(tempDb.renameTo(dbFile)) { "تعذر تثبيت قاعدة البيانات المستعادة" }
            newDbInstalled = true

            if (hasRestoredLogo && tempLogo.exists()) {
                if (logoFile.exists()) {
                    check(logoFile.renameTo(rollbackLogo)) { "تعذر استبدال الشعار الحالي" }
                    oldLogoMoved = true
                }
                check(tempLogo.renameTo(logoFile)) { "تعذر تثبيت شعار المصنع المستعاد" }
                newLogoInstalled = true
            }

            val restoredDb = DatabaseProvider.getDatabase(context)
            restoredDb.openHelper.writableDatabase
            databaseClosed = false

            // Update logoPath to current internal path if logo was restored
            val currentSettings = restoredDb.settingsDao().getSettings()
            if (currentSettings != null) {
                val updatedLogoPath = if (hasRestoredLogo && logoFile.exists()) {
                    logoFile.absolutePath
                } else if (currentSettings.logoPath.isNotBlank() && !File(currentSettings.logoPath).exists()) {
                    ""
                } else {
                    currentSettings.logoPath
                }
                if (updatedLogoPath != currentSettings.logoPath) {
                    restoredDb.settingsDao().upsert(currentSettings.copy(logoPath = updatedLogoPath))
                }
            }

            restoredDb.auditLogDao().insert(
                AuditLogEntity(
                    action = AuditAction.RESTORE_BACKUP,
                    entityType = "BACKUP",
                    performedBy = performedBy,
                    details = "استعادة نسخة احتياطية كاملة بنجاح",
                    timestamp = System.currentTimeMillis()
                )
            )

            rollbackDb.delete()
            rollbackWal.delete()
            rollbackShm.delete()
            rollbackLogo.delete()
        } catch (e: Exception) {
            if (databaseClosed || newDbInstalled) {
                try {
                    DatabaseProvider.closeDatabase()
                    if (newDbInstalled) {
                        dbFile.delete()
                        walFile.delete()
                        shmFile.delete()
                    }
                    if (oldDbMoved) rollbackDb.renameTo(dbFile)
                    if (oldWalMoved) rollbackWal.renameTo(walFile)
                    if (oldShmMoved) rollbackShm.renameTo(shmFile)

                    if (newLogoInstalled) {
                        logoFile.delete()
                        if (oldLogoMoved) rollbackLogo.renameTo(logoFile)
                    }

                    if (dbFile.exists()) {
                        DatabaseProvider.getDatabase(context).openHelper.writableDatabase
                    }
                } catch (rollbackError: Exception) {
                    e.addSuppressed(rollbackError)
                }
            }
            throw e
        } finally {
            tempDb.delete()
            File(tempDb.path + "-wal").delete()
            File(tempDb.path + "-shm").delete()
            tempLogo.delete()
        }
    }

    private fun validateBackupDatabase(context: Context, dbFile: File) {
        require(dbFile.exists() && dbFile.length() > 0L) { "ملف قاعدة البيانات المستعاد فارغ" }

        val sqlite = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        try {
            sqlite.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                require(cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)) {
                    "ملف قاعدة البيانات تالف (فشل integrity_check)"
                }
            }
            require(sqlite.version in 1..AppDatabase.DATABASE_VERSION) {
                "إصدار قاعدة البيانات (${sqlite.version}) غير متوافق"
            }

            val requiredTables = setOf(
                "items",
                "warehouses",
                "documents",
                "document_lines",
                "stock_movements",
                "users",
                "audit_logs",
                "factory_settings",
                "room_master_table"
            )
            val existingTables = mutableSetOf<String>()
            sqlite.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
                while (cursor.moveToNext()) {
                    existingTables.add(cursor.getString(0))
                }
            }
            require(existingTables.containsAll(requiredTables)) {
                "النسخة الاحتياطية ناقصة ولا تحتوي على جميع جداول النظام"
            }
        } finally {
            sqlite.close()
        }

        // Verify Room can open and migrate the candidate database cleanly
        val testDb = Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            dbFile.name
        )
            .addMigrations(DatabaseProvider.MIGRATION_1_2)
            .build()
        try {
            testDb.openHelper.writableDatabase
        } finally {
            testDb.close()
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun copyLimited(input: InputStream, output: OutputStream, maximum: Long) {
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            require(total <= maximum) { "حجم الملف أكبر من الحد المسموح" }
            output.write(buffer, 0, read)
        }
    }

    private fun readLimited(input: InputStream, maximum: Long): ByteArray {
        val out = ByteArrayOutputStream()
        copyLimited(input, out, maximum)
        return out.toByteArray()
    }
}
