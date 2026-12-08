package com.bravo.warehouse.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.bravo.warehouse.data.AppDatabase
import com.bravo.warehouse.data.entity.AuditLogEntity
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.data.model.AuditAction
import com.bravo.warehouse.data.model.UserRole
import com.bravo.warehouse.data.security.PinCodeSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class SettingsAndSecurityRepository(private val database: AppDatabase) {

    private val settingsDao = database.settingsDao()
    private val userDao = database.userDao()
    private val auditLogDao = database.auditLogDao()

    fun observeSettings(): Flow<FactorySettingsEntity> =
        settingsDao.observeSettings().map { it ?: FactorySettingsEntity() }

    fun observeAllUsers(): Flow<List<UserEntity>> = userDao.observeAllUsers()

    fun observeActiveUsers(): Flow<List<UserEntity>> = userDao.observeActiveUsers()

    fun observeRecentAuditLogs(limit: Int = 200): Flow<List<AuditLogEntity>> =
        auditLogDao.observeRecentLogs(limit)

    suspend fun getSettings(): FactorySettingsEntity =
        settingsDao.getSettings() ?: FactorySettingsEntity()

    suspend fun updateSettings(
        factoryName: String,
        dateFormat: String,
        timeFormat: String,
        currencySymbol: String,
        stagnantDaysThreshold: Int,
        performedBy: String
    ) {
        val cleanName = factoryName.trim()
        require(cleanName.isNotBlank()) { "يرجى إدخال اسم المصنع" }
        require(dateFormat in listOf("dd/MM/yyyy", "yyyy-MM-dd", "dd-MM-yyyy")) {
            "تنسيق تاريخ غير صالح"
        }
        require(timeFormat in listOf("12", "24")) { "تنسيق وقت غير صالح" }
        require(stagnantDaysThreshold in 1..3650) {
            "عدد أيام الركود يجب أن يكون بين 1 و3650"
        }

        database.withTransaction {
            val current = settingsDao.getSettings() ?: FactorySettingsEntity()

            settingsDao.upsert(
                current.copy(
                    factoryName = cleanName,
                    dateFormat = dateFormat,
                    timeFormat = timeFormat,
                    currencySymbol = currencySymbol.trim().ifBlank { "ج.م" },
                    stagnantDaysThreshold = stagnantDaysThreshold
                )
            )

            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.UPDATE_SETTINGS,
                    entityType = "SETTINGS",
                    performedBy = performedBy,
                    details = "تحديث إعدادات المصنع: $cleanName",
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun saveCustomLogoFromUri(
        context: Context,
        sourceUri: Uri,
        performedBy: String
    ): String = withContext(Dispatchers.IO) {

        val logoDir = File(context.filesDir, "branding")
            .apply { if (!exists()) mkdirs() }

        val targetFile = File(logoDir, "factory_logo.png")
        val tempFile = File(logoDir, "factory_logo.tmp")

        try {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            } ?: throw IllegalStateException("تعذر قراءة الصورة المختارة")

            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            database.withTransaction {
                val current = settingsDao.getSettings() ?: FactorySettingsEntity()

                settingsDao.upsert(
                    current.copy(logoPath = targetFile.absolutePath)
                )

                auditLogDao.insert(
                    AuditLogEntity(
                        action = AuditAction.UPDATE_SETTINGS,
                        entityType = "SETTINGS",
                        performedBy = performedBy,
                        details = "تحديث شعار المصنع",
                        timestamp = System.currentTimeMillis()
                    )
                )
            }

            targetFile.absolutePath
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    suspend fun clearCustomLogo(
        context: Context,
        performedBy: String
    ) = withContext(Dispatchers.IO) {

        val logoFile = File(
            File(context.filesDir, "branding"),
            "factory_logo.png"
        )

        database.withTransaction {
            val current = settingsDao.getSettings() ?: FactorySettingsEntity()

            settingsDao.upsert(current.copy(logoPath = ""))

            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.UPDATE_SETTINGS,
                    entityType = "SETTINGS",
                    performedBy = performedBy,
                    details = "إعادة شعار المصنع للافتراضي",
                    timestamp = System.currentTimeMillis()
                )
            )
        }

        if (logoFile.exists()) {
            logoFile.delete()
        }
    }

    suspend fun switchActiveUser(userId: Long, pinInput: String) {
        database.withTransaction {
            val user = userDao.getById(userId)
                ?: throw IllegalStateException("المستخدم غير موجود")

            check(user.isActive) { "هذا الحساب معطل" }

            val storedPin = user.pinCode
            val enteredPin = pinInput.trim()

            require(storedPin.isNotBlank()) {
                "هذا الحساب لا يحتوي على PIN. يرجى تعيين رمز مرور أولاً"
            }

            require(
                PinCodeSecurity.verify(enteredPin, storedPin)
            ) {
                "رمز المرور (PIN) غير صحيح"
            }

            // ترقية PIN القديم تلقائياً بعد نجاح التحقق.
            if (PinCodeSecurity.needsUpgrade(storedPin)) {
                userDao.update(
                    user.copy(
                        pinCode = PinCodeSecurity.hash(enteredPin)
                    )
                )
            }

            val current = settingsDao.getSettings() ?: FactorySettingsEntity()

            settingsDao.upsert(
                current.copy(activeUserId = user.id)
            )

            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.MANAGE_USER,
                    entityType = "USER",
                    entityId = user.id,
                    performedBy = user.fullName,
                    details = "تبديل المستخدم النشط إلى: ${user.fullName} (${UserRole.label(user.role)})",
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun saveUser(
        id: Long = 0L,
        username: String,
        fullName: String,
        role: String,
        pinCode: String,
        canManageMasterData: Boolean,
        canApproveDocuments: Boolean,
        canCancelDocuments: Boolean,
        canExportReports: Boolean,
        canManageBackupAndSettings: Boolean,
        isActive: Boolean,
        performedBy: String
    ): Long {

        val cleanUser = username.trim()
        val cleanFull = fullName.trim()
        val cleanPin = pinCode.trim()

        require(cleanUser.isNotBlank()) { "اسم المستخدم مطلوب" }
        require(cleanFull.isNotBlank()) { "الاسم الكامل مطلوب" }
        require(role in UserRole.ALL) { "الدور الوظيفي غير صالح" }

        return database.withTransaction {

            val dup = userDao.countByUsernameExcluding(cleanUser, id)
            require(dup == 0) {
                "اسم المستخدم «$cleanUser» مستخدم بالفعل"
            }

            val now = System.currentTimeMillis()

            if (id == 0L) {

                require(cleanPin.matches(Regex("\\d{4,12}"))) {
                    "يجب تعيين PIN جديد من 4 إلى 12 رقماً"
                }

                val newId = userDao.insert(
                    UserEntity(
                        username = cleanUser,
                        fullName = cleanFull,
                        role = role,
                        pinCode = PinCodeSecurity.hash(cleanPin),
                        canManageMasterData = canManageMasterData,
                        canApproveDocuments = canApproveDocuments,
                        canCancelDocuments = canCancelDocuments,
                        canExportReports = canExportReports,
                        canManageBackupAndSettings = canManageBackupAndSettings,
                        isActive = isActive,
                        createdAt = now
                    )
                )

                auditLogDao.insert(
                    AuditLogEntity(
                        action = AuditAction.MANAGE_USER,
                        entityType = "USER",
                        entityId = newId,
                        performedBy = performedBy,
                        details = "إضافة مستخدم: $cleanFull (${UserRole.label(role)})",
                        timestamp = now
                    )
                )

                newId

            } else {

                val existing = userDao.getById(id)
                    ?: throw IllegalStateException("المستخدم غير موجود")

                if (
                    existing.role == UserRole.ADMIN &&
                    existing.isActive &&
                    (!isActive || role != UserRole.ADMIN)
                ) {
                    val adminCount = userDao.countActiveAdmins()

                    check(adminCount > 1) {
                        "يجب بقاء مدير نظام نشط واحد على الأقل"
                    }
                }

                val updatedPin = if (cleanPin.isBlank()) {
                    require(existing.pinCode.isNotBlank()) {
                        "هذا الحساب لا يحتوي على PIN. يرجى تعيين رمز مرور جديد"
                    }
                    existing.pinCode
                } else {
                    require(cleanPin.matches(Regex("\\d{4,12}"))) {
                        "يجب أن يتكون PIN من 4 إلى 12 رقماً"
                    }
                    PinCodeSecurity.hash(cleanPin)
                }

                userDao.update(
                    existing.copy(
                        username = cleanUser,
                        fullName = cleanFull,
                        role = role,
                        pinCode = updatedPin,
                        canManageMasterData = canManageMasterData,
                        canApproveDocuments = canApproveDocuments,
                        canCancelDocuments = canCancelDocuments,
                        canExportReports = canExportReports,
                        canManageBackupAndSettings = canManageBackupAndSettings,
                        isActive = isActive
                    )
                )

                auditLogDao.insert(
                    AuditLogEntity(
                        action = AuditAction.MANAGE_USER,
                        entityType = "USER",
                        entityId = id,
                        performedBy = performedBy,
                        details = "تحديث صلاحيات المستخدم: $cleanFull",
                        timestamp = now
                    )
                )

                id
            }
        }
    }

    suspend fun logAudit(
        action: String,
        entityType: String,
        entityId: Long? = null,
        documentNumber: String? = null,
        performedBy: String,
        details: String
    ) {
        auditLogDao.insert(
            AuditLogEntity(
                action = action,
                entityType = entityType,
                entityId = entityId,
                documentNumber = documentNumber,
                performedBy = performedBy,
                details = details,
                timestamp = System.currentTimeMillis()
            )
        )
    }
}
