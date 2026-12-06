package com.bravo.warehouse.data.model

object DocumentType {
    const val SUPPLY = "SUPPLY"
    const val DISPATCH = "DISPATCH"
    const val TRANSFER = "TRANSFER"
    const val RETURN_SUPPLY = "RETURN_SUPPLY"
    const val RETURN_DISPATCH = "RETURN_DISPATCH"
    const val STOCKTAKING = "STOCKTAKING"

    val ALL = listOf(SUPPLY, DISPATCH, TRANSFER, RETURN_SUPPLY, RETURN_DISPATCH, STOCKTAKING)

    fun label(type: String): String = when (type) {
        SUPPLY -> "توريد مخزني"
        DISPATCH -> "صرف مخزني"
        TRANSFER -> "تحويل بين المخازن"
        RETURN_SUPPLY -> "مرتجع توريد (للمورد)"
        RETURN_DISPATCH -> "مرتجع صرف (للمخزن)"
        STOCKTAKING -> "جرد وتسوية"
        else -> type
    }

    fun prefix(type: String): String = when (type) {
        SUPPLY -> "SUP"
        DISPATCH -> "DSP"
        TRANSFER -> "TRF"
        RETURN_SUPPLY -> "RTS"
        RETURN_DISPATCH -> "RTD"
        STOCKTAKING -> "STK"
        else -> "DOC"
    }
}

object DocumentStatus {
    const val DRAFT = "DRAFT"
    const val APPROVED = "APPROVED"
    const val CANCELLED = "CANCELLED"

    fun label(status: String): String = when (status) {
        DRAFT -> "مسودة"
        APPROVED -> "معتمد"
        CANCELLED -> "ملغي"
        else -> status
    }
}

object MovementType {
    const val IN = "IN"
    const val OUT = "OUT"
    const val TRANSFER_IN = "TRANSFER_IN"
    const val TRANSFER_OUT = "TRANSFER_OUT"
    const val RETURN_IN = "RETURN_IN"
    const val RETURN_OUT = "RETURN_OUT"
    const val ADJUSTMENT_IN = "ADJUSTMENT_IN"
    const val ADJUSTMENT_OUT = "ADJUSTMENT_OUT"
    const val REVERSAL_IN = "REVERSAL_IN"
    const val REVERSAL_OUT = "REVERSAL_OUT"

    val INCOMING_TYPES = setOf(IN, TRANSFER_IN, RETURN_IN, ADJUSTMENT_IN, REVERSAL_IN)
    val OUTGOING_TYPES = setOf(OUT, TRANSFER_OUT, RETURN_OUT, ADJUSTMENT_OUT, REVERSAL_OUT)

    fun isIncoming(type: String): Boolean = type in INCOMING_TYPES

    fun sign(type: String): Double = if (isIncoming(type)) 1.0 else -1.0

    fun label(type: String): String = when (type) {
        IN -> "وارد توريد"
        OUT -> "منصرف"
        TRANSFER_IN -> "استلام تحويل"
        TRANSFER_OUT -> "صرف تحويل"
        RETURN_IN -> "مرتجع صرف للمخزن"
        RETURN_OUT -> "مرتجع توريد للمورد"
        ADJUSTMENT_IN -> "تسوية جرد بالزيادة"
        ADJUSTMENT_OUT -> "تسوية جرد بالعجز"
        REVERSAL_IN -> "عكس قيد (وارد)"
        REVERSAL_OUT -> "عكس قيد (منصرف)"
        else -> type
    }
}

object UserRole {
    const val ADMIN = "ADMIN"
    const val MANAGER = "MANAGER"
    const val OPERATOR = "OPERATOR"
    const val VIEWER = "VIEWER"

    val ALL = listOf(ADMIN, MANAGER, OPERATOR, VIEWER)

    fun label(role: String): String = when (role) {
        ADMIN -> "مدير النظام"
        MANAGER -> "مشرف مخازن"
        OPERATOR -> "أمين مخزن"
        VIEWER -> "مراقب (قراءة فقط)"
        else -> role
    }
}

object AuditAction {
    const val CREATE_ITEM = "CREATE_ITEM"
    const val UPDATE_ITEM = "UPDATE_ITEM"
    const val TOGGLE_ITEM = "TOGGLE_ITEM"
    const val CREATE_WAREHOUSE = "CREATE_WAREHOUSE"
    const val UPDATE_WAREHOUSE = "UPDATE_WAREHOUSE"
    const val TOGGLE_WAREHOUSE = "TOGGLE_WAREHOUSE"
    const val DELETE_WAREHOUSE = "DELETE_WAREHOUSE"
    const val SET_DEFAULT_WAREHOUSE = "SET_DEFAULT_WAREHOUSE"
    const val SAVE_DRAFT = "SAVE_DRAFT"
    const val DELETE_DRAFT = "DELETE_DRAFT"
    const val APPROVE_DOCUMENT = "APPROVE_DOCUMENT"
    const val CANCEL_DOCUMENT = "CANCEL_DOCUMENT"
    const val EXPORT_BACKUP = "EXPORT_BACKUP"
    const val RESTORE_BACKUP = "RESTORE_BACKUP"
    const val UPDATE_SETTINGS = "UPDATE_SETTINGS"
    const val MANAGE_USER = "MANAGE_USER"

    fun label(action: String): String = when (action) {
        CREATE_ITEM -> "إضافة صنف"
        UPDATE_ITEM -> "تعديل صنف"
        TOGGLE_ITEM -> "تغيير حالة صنف"
        CREATE_WAREHOUSE -> "إضافة مخزن"
        UPDATE_WAREHOUSE -> "تعديل مخزن"
        TOGGLE_WAREHOUSE -> "تغيير حالة مخزن"
        DELETE_WAREHOUSE -> "حذف مخزن"
        SET_DEFAULT_WAREHOUSE -> "تعيين مخزن افتراضي"
        SAVE_DRAFT -> "حفظ مسودة مستند"
        DELETE_DRAFT -> "حذف مسودة"
        APPROVE_DOCUMENT -> "اعتماد مستند"
        CANCEL_DOCUMENT -> "إلغاء وعكس مستند"
        EXPORT_BACKUP -> "تصدير نسخة احتياطية"
        RESTORE_BACKUP -> "استعادة نسخة احتياطية"
        UPDATE_SETTINGS -> "تحديث الإعدادات"
        MANAGE_USER -> "إدارة مستخدم"
        else -> action
    }
}
