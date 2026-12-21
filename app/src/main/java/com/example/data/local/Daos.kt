package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY modifiedAt DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE lastOpenedAt > 0 ORDER BY lastOpenedAt DESC LIMIT 30")
    fun observeRecent(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isFavorite = 1 ORDER BY modifiedAt DESC")
    fun observeFavorites(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DocumentEntity?

    @Query("SELECT COUNT(*) FROM documents")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(document: DocumentEntity): Long

    @Update
    suspend fun update(document: DocumentEntity)

    @Delete
    suspend fun delete(document: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE documents SET lastOpenedAt = :timestamp, lastPosition = :position, progressPercent = :progress WHERE id = :id")
    suspend fun updateReadingProgress(id: Long, timestamp: Long, position: Int, progress: Float)

    @Query("UPDATE documents SET sizeBytes = :sizeBytes, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun updateFileStats(id: Long, sizeBytes: Long, modifiedAt: Long)

    @Query("UPDATE documents SET folderId = :folderId WHERE id = :id")
    suspend fun moveToFolder(id: Long, folderId: Long?)

    @Query("UPDATE documents SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE documents SET title = :title, fileName = :fileName, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun rename(id: Long, title: String, fileName: String, modifiedAt: Long)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: FolderEntity): Long

    @Update
    suspend fun update(folder: FolderEntity)

    @Delete
    suspend fun delete(folder: FolderEntity)
}

@Dao
interface PdfAnnotationDao {
    @Query("SELECT * FROM pdf_annotations WHERE documentId = :documentId ORDER BY pageIndex ASC, createdAt ASC")
    fun observeForDocument(documentId: Long): Flow<List<PdfAnnotationEntity>>

    @Query("SELECT * FROM pdf_annotations WHERE documentId = :documentId ORDER BY pageIndex ASC, createdAt ASC")
    suspend fun getForDocument(documentId: Long): List<PdfAnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(annotation: PdfAnnotationEntity): Long

    @Update
    suspend fun update(annotation: PdfAnnotationEntity)

    @Query("DELETE FROM pdf_annotations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM pdf_annotations WHERE documentId = :documentId AND pageIndex = :pageIndex")
    suspend fun clearPage(documentId: Long, pageIndex: Int)
}

@Dao
interface DocumentNoteDao {
    @Query("SELECT * FROM document_notes WHERE documentId = :documentId ORDER BY createdAt DESC")
    fun observeForDocument(documentId: Long): Flow<List<DocumentNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: DocumentNoteEntity): Long

    @Query("DELETE FROM document_notes WHERE id = :id")
    suspend fun deleteById(id: Long)
}
