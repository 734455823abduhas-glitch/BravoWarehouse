package com.bravo.warehouse.data.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.bravo.warehouse.data.entity.DocumentEntity
import com.bravo.warehouse.data.entity.DocumentLineEntity
import kotlinx.coroutines.flow.Flow

data class DocumentWithLines(
    @Embedded val document: DocumentEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "documentId"
    )
    val lines: List<DocumentLineEntity>
)

data class ReturnedQtyTuple(
    val itemId: Long,
    val returnedQty: Double
)

@Dao
interface DocumentDao {

    @Transaction
    @Query("SELECT * FROM documents ORDER BY documentDate DESC, id DESC")
    fun observeAllDocumentsWithLines(): Flow<List<DocumentWithLines>>

    @Transaction
    @Query("SELECT * FROM documents WHERE id = :documentId LIMIT 1")
    suspend fun getDocumentWithLines(documentId: Long): DocumentWithLines?

    @Transaction
    @Query("SELECT * FROM documents WHERE id = :documentId LIMIT 1")
    fun observeDocumentWithLines(documentId: Long): Flow<DocumentWithLines?>

    @Query("SELECT * FROM documents WHERE id = :documentId LIMIT 1")
    suspend fun getById(documentId: Long): DocumentEntity?

    @Query("SELECT COUNT(*) FROM documents WHERE LOWER(TRIM(documentNumber)) = LOWER(TRIM(:documentNumber)) AND id != :excludeId")
    suspend fun countByDocumentNumberExcluding(documentNumber: String, excludeId: Long = 0L): Int

    @Query("SELECT COUNT(*) FROM documents WHERE documentNumber LIKE :prefix || '%'")
    suspend fun countByNumberPrefix(prefix: String): Int

    @Query("SELECT * FROM documents WHERE documentType = :type AND status = 'APPROVED' ORDER BY documentDate DESC, id DESC")
    fun observeApprovedByType(type: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM document_lines WHERE documentId = :documentId ORDER BY id ASC")
    suspend fun getLines(documentId: Long): List<DocumentLineEntity>

    @Query(
        """
        SELECT dl.itemId AS itemId, COALESCE(SUM(dl.quantity), 0) AS returnedQty
        FROM document_lines dl
        INNER JOIN documents d ON d.id = dl.documentId
        WHERE d.referenceDocumentId = :referenceDocumentId
          AND d.status = 'APPROVED'
        GROUP BY dl.itemId
        """
    )
    suspend fun getApprovedReturnedQuantities(referenceDocumentId: Long): List<ReturnedQtyTuple>

    @Query("SELECT COUNT(*) FROM documents WHERE referenceDocumentId = :documentId AND status IN ('DRAFT', 'APPROVED')")
    suspend fun countActiveReturnsForDocument(documentId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDocument(document: DocumentEntity): Long

    @Update
    suspend fun updateDocument(document: DocumentEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLines(lines: List<DocumentLineEntity>)

    @Query("DELETE FROM document_lines WHERE documentId = :documentId")
    suspend fun deleteLinesByDocumentId(documentId: Long)

    @Query("DELETE FROM documents WHERE id = :documentId AND status = 'DRAFT'")
    suspend fun deleteDraftDocument(documentId: Long): Int

    @Query("UPDATE documents SET status = 'APPROVED', approvedAt = :approvedAt, updatedAt = :approvedAt WHERE id = :documentId AND status = 'DRAFT'")
    suspend fun markApproved(documentId: Long, approvedAt: Long): Int

    @Query("UPDATE documents SET status = 'CANCELLED', cancelledAt = :cancelledAt, updatedAt = :cancelledAt, cancelReason = :reason WHERE id = :documentId AND status = 'APPROVED'")
    suspend fun markCancelled(documentId: Long, cancelledAt: Long, reason: String): Int
}
