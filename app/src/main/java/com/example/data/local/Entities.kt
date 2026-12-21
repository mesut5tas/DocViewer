package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val colorHex: Long = 0xFF0F4C5C,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("folderId"), Index("format"), Index("lastOpenedAt")]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val fileName: String,
    val format: String, // DocumentFormat.name
    val localPath: String,
    val sourceUri: String? = null,
    val sizeBytes: Long = 0L,
    val folderId: Long? = null,
    val isFavorite: Boolean = false,
    val tags: String = "",
    val lastPosition: Int = 0, // page or chapter or slide index
    val progressPercent: Float = 0f, // 0f..1f
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L
)

@Entity(
    tableName = "pdf_annotations",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId"), Index("pageIndex")]
)
data class PdfAnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val pageIndex: Int,
    val tool: String, // PdfTool.name
    val colorArgb: Long,
    val strokeWidth: Float,
    val pointsSerialized: String, // "x,y;x,y;..." normalized 0f..1f
    val noteText: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "document_notes",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId")]
)
data class DocumentNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val sectionIndex: Int,
    val sectionTitle: String,
    val noteText: String,
    val createdAt: Long = System.currentTimeMillis()
)
