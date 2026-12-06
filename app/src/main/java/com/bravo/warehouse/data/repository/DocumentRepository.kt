package com.bravo.warehouse.data.repository

import androidx.room.withTransaction
import com.bravo.warehouse.data.AppDatabase
import com.bravo.warehouse.data.dao.DocumentWithLines
import com.bravo.warehouse.data.entity.AuditLogEntity
import com.bravo.warehouse.data.entity.DocumentEntity
import com.bravo.warehouse.data.entity.DocumentLineEntity
import com.bravo.warehouse.data.entity.StockMovementEntity
import com.bravo.warehouse.data.model.AuditAction
import com.bravo.warehouse.data.model.DocumentStatus
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.data.model.MovementType
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class DraftLineInput(
    val itemId: Long,
    val quantity: Double,
    val unitPrice: Double? = null,
    val actualQuantity: Double? = null,
    val notes: String = ""
)

class DocumentRepository(private val database: AppDatabase) {

    private val documentDao = database.documentDao()
    private val itemDao = database.itemDao()
    private val warehouseDao = database.warehouseDao()
    private val movementDao = database.stockMovementDao()
    private val auditLogDao = database.auditLogDao()

    fun observeAllDocumentsWithLines(): Flow<List<DocumentWithLines>> =
        documentDao.observeAllDocumentsWithLines()

    fun observeDocumentWithLines(documentId: Long): Flow<DocumentWithLines?> =
        documentDao.observeDocumentWithLines(documentId)

    fun observeApprovedByType(type: String): Flow<List<DocumentEntity>> =
        documentDao.observeApprovedByType(type)

    suspend fun getDocumentWithLines(documentId: Long): DocumentWithLines? =
        documentDao.getDocumentWithLines(documentId)

    suspend fun getReturnableRemainingMap(referenceDocumentId: Long): Map<Long, Double> {
        val refDoc = documentDao.getDocumentWithLines(referenceDocumentId) ?: return emptyMap()
        if (refDoc.document.status != DocumentStatus.APPROVED) return emptyMap()

        val alreadyReturned = documentDao.getApprovedReturnedQuantities(referenceDocumentId)
            .associate { it.itemId to it.returnedQty }

        return refDoc.lines.associate { line ->
            val returned = alreadyReturned[line.itemId] ?: 0.0
            line.itemId to (line.quantity - returned).coerceAtLeast(0.0)
        }
    }

    suspend fun generateDocumentNumber(documentType: String): String {
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val basePrefix = "${DocumentType.prefix(documentType)}-$datePart-"
        var seq = documentDao.countByNumberPrefix(basePrefix) + 1
        var candidate = "$basePrefix${seq.toString().padStart(4, '0')}"
        while (documentDao.countByDocumentNumberExcluding(candidate, 0L) > 0) {
            seq++
            candidate = "$basePrefix${seq.toString().padStart(4, '0')}"
        }
        return candidate
    }

    suspend fun saveDraft(
        documentId: Long = 0L,
        documentNumber: String,
        documentType: String,
        warehouseId: Long,
        destinationWarehouseId: Long? = null,
        referenceDocumentId: Long? = null,
        partyName: String = "",
        department: String = "",
        invoiceNumber: String = "",
        notes: String = "",
        documentDate: Long = System.currentTimeMillis(),
        lines: List<DraftLineInput>,
        performedBy: String
    ): Long {
        val cleanNumber = documentNumber.trim()
        require(documentType in DocumentType.ALL) { "نوع المستند غير معروف" }
        require(cleanNumber.isNotBlank()) { "رقم المستند مطلوب" }
        require(warehouseId > 0L) { "يرجى اختيار المخزن" }
        require(lines.isNotEmpty()) { "يجب إضافة صنف واحد على الأقل للمستند" }
        require(lines.map { it.itemId }.distinct().size == lines.size) { "لا يسمح بتكرار الصنف داخل نفس المستند" }

        if (documentType == DocumentType.TRANSFER) {
            require(destinationWarehouseId != null && destinationWarehouseId > 0L) { "يرجى اختيار المخزن المستلم" }
            require(destinationWarehouseId != warehouseId) { "لا يمكن التحويل إلى نفس المخزن" }
        }

        if (documentType == DocumentType.SUPPLY) {
            require(partyName.isNotBlank()) { "يرجى إدخال اسم المورد" }
        }

        if (documentType == DocumentType.DISPATCH) {
            require(partyName.isNotBlank()) { "يرجى إدخال اسم المستلم / الجهة المستلمة" }
        }

        if (documentType == DocumentType.RETURN_SUPPLY || documentType == DocumentType.RETURN_DISPATCH) {
            require(referenceDocumentId != null && referenceDocumentId > 0L) { "يجب ربط المرتجع بالمستند الأصلي" }
        }

        lines.forEach { line ->
            require(line.itemId > 0L) { "صنف غير صالح" }
            if (documentType == DocumentType.STOCKTAKING) {
                val actual = line.actualQuantity ?: line.quantity
                require(actual.isFinite() && actual >= 0.0) { "الكمية الفعلية للجرد يجب أن تكون صفراً أو أكبر" }
            } else {
                require(line.quantity.isFinite() && line.quantity > 0.0) { "الكمية يجب أن تكون أكبر من صفر" }
            }
            if (line.unitPrice != null) {
                require(line.unitPrice.isFinite() && line.unitPrice >= 0.0) { "سعر الوحدة غير صالح" }
            }
        }

        return database.withTransaction {
            val duplicates = documentDao.countByDocumentNumberExcluding(cleanNumber, documentId)
            require(duplicates == 0) { "رقم المستند «$cleanNumber» مستخدم بالفعل" }

            val warehouse = warehouseDao.getById(warehouseId)
                ?: throw IllegalStateException("المخزن غير موجود")
            check(warehouse.isActive) { "المخزن المحدد معطل" }

            if (documentType == DocumentType.TRANSFER && destinationWarehouseId != null) {
                val dest = warehouseDao.getById(destinationWarehouseId)
                    ?: throw IllegalStateException("المخزن المستلم غير موجود")
                check(dest.isActive) { "المخزن المستلم معطل" }
            }

            if (documentType == DocumentType.RETURN_SUPPLY || documentType == DocumentType.RETURN_DISPATCH) {
                val refDoc = documentDao.getDocumentWithLines(referenceDocumentId!!)
                    ?: throw IllegalStateException("المستند الأصلي غير موجود")
                check(refDoc.document.status == DocumentStatus.APPROVED) { "يجب أن يكون المستند الأصلي معتمداً" }
                val expectedRefType = if (documentType == DocumentType.RETURN_SUPPLY) {
                    DocumentType.SUPPLY
                } else {
                    DocumentType.DISPATCH
                }
                check(refDoc.document.documentType == expectedRefType) { "نوع المستند الأصلي غير متطابق مع نوع المرتجع" }
                check(refDoc.document.warehouseId == warehouseId) { "مخزن المرتجع يجب أن يطابق مخزن المستند الأصلي" }

                val remaining = getReturnableRemainingMap(referenceDocumentId)
                lines.forEach { line ->
                    val maxReturnable = remaining[line.itemId] ?: 0.0
                    check(line.quantity <= maxReturnable + 0.000001) {
                        "كمية المرتجع تتجاوز الكمية المتبقية القابلة للإرجاع ($maxReturnable)"
                    }
                }
            }

            for (line in lines) {
                val item = itemDao.getById(line.itemId) ?: throw IllegalStateException("أحد الأصناف غير موجود")
                check(item.isActive) { "الصنف «${item.name}» معطل ولا يمكن إضافته" }
            }

            val now = System.currentTimeMillis()
            val savedDocId: Long

            if (documentId == 0L) {
                savedDocId = documentDao.insertDocument(
                    DocumentEntity(
                        documentNumber = cleanNumber,
                        documentType = documentType,
                        status = DocumentStatus.DRAFT,
                        warehouseId = warehouseId,
                        destinationWarehouseId = destinationWarehouseId,
                        referenceDocumentId = referenceDocumentId,
                        partyName = partyName.trim(),
                        department = department.trim(),
                        invoiceNumber = invoiceNumber.trim(),
                        notes = notes.trim(),
                        documentDate = documentDate,
                        createdBy = performedBy,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else {
                val existing = documentDao.getById(documentId)
                    ?: throw IllegalStateException("المستند غير موجود")
                check(existing.status == DocumentStatus.DRAFT) { "لا يمكن تعديل مستند معتمد أو ملغي" }

                documentDao.updateDocument(
                    existing.copy(
                        documentNumber = cleanNumber,
                        warehouseId = warehouseId,
                        destinationWarehouseId = destinationWarehouseId,
                        referenceDocumentId = referenceDocumentId,
                        partyName = partyName.trim(),
                        department = department.trim(),
                        invoiceNumber = invoiceNumber.trim(),
                        notes = notes.trim(),
                        documentDate = documentDate,
                        updatedAt = now
                    )
                )
                documentDao.deleteLinesByDocumentId(documentId)
                savedDocId = documentId
            }

            val lineEntities = mutableListOf<DocumentLineEntity>()
            for (line in lines) {
                if (documentType == DocumentType.STOCKTAKING) {
                    val sysQty = movementDao.getBalance(line.itemId, warehouseId)
                    val actualQty = line.actualQuantity ?: line.quantity
                    lineEntities.add(
                        DocumentLineEntity(
                            documentId = savedDocId,
                            itemId = line.itemId,
                            quantity = actualQty,
                            systemQuantity = sysQty,
                            actualQuantity = actualQty,
                            notes = line.notes.trim()
                        )
                    )
                } else {
                    val total = line.unitPrice?.let { it * line.quantity }
                    lineEntities.add(
                        DocumentLineEntity(
                            documentId = savedDocId,
                            itemId = line.itemId,
                            quantity = line.quantity,
                            unitPrice = line.unitPrice,
                            lineTotal = total,
                            notes = line.notes.trim()
                        )
                    )
                }
            }
            documentDao.insertLines(lineEntities)

            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.SAVE_DRAFT,
                    entityType = "DOCUMENT",
                    entityId = savedDocId,
                    documentNumber = cleanNumber,
                    performedBy = performedBy,
                    details = "حفظ مسودة ${DocumentType.label(documentType)} (${lines.size} أصناف)",
                    timestamp = now
                )
            )
            savedDocId
        }
    }

    suspend fun deleteDraft(documentId: Long, performedBy: String) {
        database.withTransaction {
            val doc = documentDao.getById(documentId) ?: throw IllegalStateException("المستند غير موجود")
            check(doc.status == DocumentStatus.DRAFT) { "لا يمكن حذف مستند غير مسودة" }
            val deleted = documentDao.deleteDraftDocument(documentId)
            check(deleted == 1) { "تعذر حذف المسودة" }

            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.DELETE_DRAFT,
                    entityType = "DOCUMENT",
                    entityId = documentId,
                    documentNumber = doc.documentNumber,
                    performedBy = performedBy,
                    details = "حذف مسودة ${DocumentType.label(doc.documentType)}",
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun approveDocument(documentId: Long, performedBy: String) {
        database.withTransaction {
            val docWithLines = documentDao.getDocumentWithLines(documentId)
                ?: throw IllegalStateException("المستند غير موجود")
            val doc = docWithLines.document
            val lines = docWithLines.lines

            check(doc.status == DocumentStatus.DRAFT) { "تم اعتماد أو إلغاء هذا المستند مسبقاً" }
            check(lines.isNotEmpty()) { "لا يمكن اعتماد مستند فارغ من الأصناف" }

            val warehouse = warehouseDao.getById(doc.warehouseId)
                ?: throw IllegalStateException("المخزن غير موجود")
            check(warehouse.isActive) { "المخزن «${warehouse.name}» معطل" }

            val now = System.currentTimeMillis()
            val movements = mutableListOf<StockMovementEntity>()

            when (doc.documentType) {
                DocumentType.SUPPLY -> {
                    require(doc.partyName.isNotBlank()) { "اسم المورد مطلوب" }
                    for (line in lines) {
                        val item = itemDao.getById(line.itemId)
                            ?: throw IllegalStateException("صنف غير موجود")
                        check(item.isActive) { "الصنف «${item.name}» معطل" }
                        require(line.quantity > 0.0) { "الكمية غير صالحة للصنف ${item.name}" }

                        val unitCost = line.unitPrice ?: item.costPrice
                        val totalCost = unitCost?.let { it * line.quantity }

                        if (item.costPrice == null && line.unitPrice != null && line.unitPrice > 0.0) {
                            itemDao.update(item.copy(costPrice = line.unitPrice, updatedAt = now))
                        }

                        movements.add(
                            StockMovementEntity(
                                documentId = doc.id,
                                documentNumber = doc.documentNumber,
                                movementType = MovementType.IN,
                                itemId = line.itemId,
                                warehouseId = doc.warehouseId,
                                quantity = line.quantity,
                                unitCost = unitCost,
                                totalCost = totalCost,
                                movementDate = doc.documentDate,
                                createdBy = performedBy,
                                notes = doc.notes
                            )
                        )
                    }
                }

                DocumentType.DISPATCH -> {
                    require(doc.partyName.isNotBlank()) { "اسم المستلم مطلوب" }
                    for (line in lines) {
                        val item = itemDao.getById(line.itemId)
                            ?: throw IllegalStateException("صنف غير موجود")
                        check(item.isActive) { "الصنف «${item.name}» معطل" }
                        require(line.quantity > 0.0) { "الكمية غير صالحة" }

                        val balance = movementDao.getBalance(line.itemId, doc.warehouseId)
                        check(line.quantity <= balance + 0.000001) {
                            "الرصيد غير كافٍ للصنف «${item.name}» (المتاح: $balance، المطلوب: ${line.quantity})"
                        }

                        movements.add(
                            StockMovementEntity(
                                documentId = doc.id,
                                documentNumber = doc.documentNumber,
                                movementType = MovementType.OUT,
                                itemId = line.itemId,
                                warehouseId = doc.warehouseId,
                                quantity = line.quantity,
                                unitCost = item.costPrice,
                                totalCost = item.costPrice?.let { it * line.quantity },
                                movementDate = doc.documentDate,
                                createdBy = performedBy,
                                notes = buildString {
                                    append("صرف إلى: ${doc.partyName}")
                                    if (doc.department.isNotBlank()) append(" (${doc.department})")
                                    if (doc.notes.isNotBlank()) append(" - ${doc.notes}")
                                }
                            )
                        )
                    }
                }

                DocumentType.TRANSFER -> {
                    val destId = doc.destinationWarehouseId
                        ?: throw IllegalStateException("المخزن المستلم غير محدد")
                    check(destId != doc.warehouseId) { "لا يمكن التحويل إلى نفس المخزن" }
                    val destWarehouse = warehouseDao.getById(destId)
                        ?: throw IllegalStateException("المخزن المستلم غير موجود")
                    check(destWarehouse.isActive) { "المخزن المستلم «${destWarehouse.name}» معطل" }

                    for (line in lines) {
                        val item = itemDao.getById(line.itemId)
                            ?: throw IllegalStateException("صنف غير موجود")
                        check(item.isActive) { "الصنف «${item.name}» معطل" }
                        require(line.quantity > 0.0) { "الكمية غير صالحة" }

                        val sourceBalance = movementDao.getBalance(line.itemId, doc.warehouseId)
                        check(line.quantity <= sourceBalance + 0.000001) {
                            "الرصيد غير كافٍ في مخزن المصدر للصنف «${item.name}» (المتاح: $sourceBalance)"
                        }

                        movements.add(
                            StockMovementEntity(
                                documentId = doc.id,
                                documentNumber = doc.documentNumber,
                                movementType = MovementType.TRANSFER_OUT,
                                itemId = line.itemId,
                                warehouseId = doc.warehouseId,
                                quantity = line.quantity,
                                unitCost = item.costPrice,
                                totalCost = item.costPrice?.let { it * line.quantity },
                                movementDate = doc.documentDate,
                                createdBy = performedBy,
                                notes = "تحويل إلى ${destWarehouse.name}" + if (doc.notes.isNotBlank()) " - ${doc.notes}" else ""
                            )
                        )
                        movements.add(
                            StockMovementEntity(
                                documentId = doc.id,
                                documentNumber = doc.documentNumber,
                                movementType = MovementType.TRANSFER_IN,
                                itemId = line.itemId,
                                warehouseId = destId,
                                quantity = line.quantity,
                                unitCost = item.costPrice,
                                totalCost = item.costPrice?.let { it * line.quantity },
                                movementDate = doc.documentDate,
                                createdBy = performedBy,
                                notes = "تحويل من ${warehouse.name}" + if (doc.notes.isNotBlank()) " - ${doc.notes}" else ""
                            )
                        )
                    }
                }

                DocumentType.RETURN_SUPPLY -> {
                    val refId = doc.referenceDocumentId
                        ?: throw IllegalStateException("مستند التوريد الأصلي غير محدد")
                    val refDoc = documentDao.getDocumentWithLines(refId)
                        ?: throw IllegalStateException("مستند التوريد الأصلي غير موجود")
                    check(refDoc.document.status == DocumentStatus.APPROVED && refDoc.document.documentType == DocumentType.SUPPLY) {
                        "يجب ربط مرتجع التوريد بمستند توريد معتمد"
                    }

                    val remainingMap = getReturnableRemainingMap(refId)
                    for (line in lines) {
                        val item = itemDao.getById(line.itemId)
                            ?: throw IllegalStateException("صنف غير موجود")
                        check(item.isActive) { "الصنف «${item.name}» معطل" }

                        val maxReturnable = remainingMap[line.itemId] ?: 0.0
                        check(line.quantity <= maxReturnable + 0.000001) {
                            "كمية مرتجع الصنف «${item.name}» تتجاوز المتبقي من الفاتورة الأصلية ($maxReturnable)"
                        }

                        val balance = movementDao.getBalance(line.itemId, doc.warehouseId)
                        check(line.quantity <= balance + 0.000001) {
                            "الرصيد الحالي لا يكفي لإرجاع الصنف «${item.name}» للمورد (المتاح: $balance)"
                        }

                        val origUnitPrice = refDoc.lines.firstOrNull { it.itemId == line.itemId }?.unitPrice ?: item.costPrice
                        movements.add(
                            StockMovementEntity(
                                documentId = doc.id,
                                documentNumber = doc.documentNumber,
                                movementType = MovementType.RETURN_OUT,
                                itemId = line.itemId,
                                warehouseId = doc.warehouseId,
                                quantity = line.quantity,
                                unitCost = origUnitPrice,
                                totalCost = origUnitPrice?.let { it * line.quantity },
                                movementDate = doc.documentDate,
                                createdBy = performedBy,
                                notes = "مرتجع توريد للمستند ${refDoc.document.documentNumber}"
                            )
                        )
                    }
                }

                DocumentType.RETURN_DISPATCH -> {
                    val refId = doc.referenceDocumentId
                        ?: throw IllegalStateException("مستند الصرف الأصلي غير محدد")
                    val refDoc = documentDao.getDocumentWithLines(refId)
                        ?: throw IllegalStateException("مستند الصرف الأصلي غير موجود")
                    check(refDoc.document.status == DocumentStatus.APPROVED && refDoc.document.documentType == DocumentType.DISPATCH) {
                        "يجب ربط مرتجع الصرف بمستند صرف معتمد"
                    }

                    val remainingMap = getReturnableRemainingMap(refId)
                    for (line in lines) {
                        val item = itemDao.getById(line.itemId)
                            ?: throw IllegalStateException("صنف غير موجود")
                        check(item.isActive) { "الصنف «${item.name}» معطل" }

                        val maxReturnable = remainingMap[line.itemId] ?: 0.0
                        check(line.quantity <= maxReturnable + 0.000001) {
                            "كمية مرتجع الصنف «${item.name}» تتجاوز المتبقي من مستند الصرف ($maxReturnable)"
                        }

                        movements.add(
                            StockMovementEntity(
                                documentId = doc.id,
                                documentNumber = doc.documentNumber,
                                movementType = MovementType.RETURN_IN,
                                itemId = line.itemId,
                                warehouseId = doc.warehouseId,
                                quantity = line.quantity,
                                unitCost = item.costPrice,
                                totalCost = item.costPrice?.let { it * line.quantity },
                                movementDate = doc.documentDate,
                                createdBy = performedBy,
                                notes = "مرتجع صرف للمستند ${refDoc.document.documentNumber}"
                            )
                        )
                    }
                }

                DocumentType.STOCKTAKING -> {
                    val updatedLines = mutableListOf<DocumentLineEntity>()
                    for (line in lines) {
                        val item = itemDao.getById(line.itemId)
                            ?: throw IllegalStateException("صنف غير موجود")
                        check(item.isActive) { "الصنف «${item.name}» معطل" }

                        val liveSystemBalance = movementDao.getBalance(line.itemId, doc.warehouseId)
                        val actualQty = line.actualQuantity ?: line.quantity
                        require(actualQty.isFinite() && actualQty >= 0.0) { "كمية جرد غير صالحة" }

                        val diff = actualQty - liveSystemBalance
                        updatedLines.add(
                            line.copy(
                                systemQuantity = liveSystemBalance,
                                actualQuantity = actualQty,
                                quantity = actualQty
                            )
                        )

                        if (abs(diff) > 0.000001) {
                            val adjQty = abs(diff)
                            val adjType = if (diff > 0) MovementType.ADJUSTMENT_IN else MovementType.ADJUSTMENT_OUT
                            if (adjType == MovementType.ADJUSTMENT_OUT) {
                                check(adjQty <= liveSystemBalance + 0.000001) {
                                    "لا يمكن تسجيل عجز يتجاوز الرصيد الدفتري للصنف «${item.name}»"
                                }
                            }
                            movements.add(
                                StockMovementEntity(
                                    documentId = doc.id,
                                    documentNumber = doc.documentNumber,
                                    movementType = adjType,
                                    itemId = line.itemId,
                                    warehouseId = doc.warehouseId,
                                    quantity = adjQty,
                                    unitCost = item.costPrice,
                                    totalCost = item.costPrice?.let { it * adjQty },
                                    movementDate = doc.documentDate,
                                    createdBy = performedBy,
                                    notes = "تسوية جرد: دفتري $liveSystemBalance / فعلي $actualQty"
                                )
                            )
                        }
                    }
                    documentDao.deleteLinesByDocumentId(doc.id)
                    documentDao.insertLines(updatedLines)
                }
            }

            if (movements.isNotEmpty()) {
                movementDao.insertAll(movements)
            }

            val updated = documentDao.markApproved(doc.id, now)
            check(updated == 1) { "تعذر تحديث حالة المستند إلى معتمد" }

            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.APPROVE_DOCUMENT,
                    entityType = "DOCUMENT",
                    entityId = doc.id,
                    documentNumber = doc.documentNumber,
                    performedBy = performedBy,
                    details = "اعتماد ${DocumentType.label(doc.documentType)} (${movements.size} حركة)",
                    timestamp = now
                )
            )
        }
    }

    suspend fun cancelApprovedDocument(
        documentId: Long,
        reason: String,
        performedBy: String
    ) {
        val cleanReason = reason.trim()
        require(cleanReason.isNotBlank()) { "يرجى إدخال سبب الإلغاء" }

        database.withTransaction {
            val doc = documentDao.getById(documentId)
                ?: throw IllegalStateException("المستند غير موجود")
            check(doc.status == DocumentStatus.APPROVED) { "يمكن إلغاء المستندات المعتمدة فقط عبر القيود العكسية" }

            val activeReturns = documentDao.countActiveReturnsForDocument(documentId)
            check(activeReturns == 0) {
                "لا يمكن إلغاء المستند لوجود مستندات مرتجع مرتبطة به"
            }

            val originalMovements = movementDao.getByDocumentId(documentId)
            val now = System.currentTimeMillis()
            val reversals = mutableListOf<StockMovementEntity>()

            // Check that reversing incoming movements won't create negative stock
            val requiredDeductions = originalMovements
                .filter { MovementType.isIncoming(it.movementType) }
                .groupBy { it.itemId to it.warehouseId }
                .mapValues { (_, list) -> list.sumOf { it.quantity } }

            for ((key, qtyToDeduct) in requiredDeductions) {
                val (itemId, warehouseId) = key
                val balance = movementDao.getBalance(itemId, warehouseId)
                check(qtyToDeduct <= balance + 0.000001) {
                    val itemName = itemDao.getById(itemId)?.name ?: "#$itemId"
                    "لا يمكن عكس المستند لأن الرصيد الحالي للصنف «$itemName» ($balance) أقل من الكمية المراد خصمها ($qtyToDeduct)"
                }
            }

            for (movement in originalMovements) {
                val reverseType = if (MovementType.isIncoming(movement.movementType)) {
                    MovementType.REVERSAL_OUT
                } else {
                    MovementType.REVERSAL_IN
                }
                reversals.add(
                    StockMovementEntity(
                        documentId = doc.id,
                        documentNumber = doc.documentNumber,
                        movementType = reverseType,
                        itemId = movement.itemId,
                        warehouseId = movement.warehouseId,
                        quantity = movement.quantity,
                        unitCost = movement.unitCost,
                        totalCost = movement.totalCost,
                        movementDate = now,
                        createdBy = performedBy,
                        notes = "قيد عكسي لإلغاء ${doc.documentNumber}: $cleanReason"
                    )
                )
            }

            if (reversals.isNotEmpty()) {
                movementDao.insertAll(reversals)
            }

            val cancelled = documentDao.markCancelled(doc.id, now, cleanReason)
            check(cancelled == 1) { "تعذر إلغاء المستند" }

            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.CANCEL_DOCUMENT,
                    entityType = "DOCUMENT",
                    entityId = doc.id,
                    documentNumber = doc.documentNumber,
                    performedBy = performedBy,
                    details = "إلغاء المستند وتسجيل ${reversals.size} قيد عكسي. السبب: $cleanReason",
                    timestamp = now
                )
            )
        }
    }
}
