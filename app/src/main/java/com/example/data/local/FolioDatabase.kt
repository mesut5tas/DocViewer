package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DocumentEntity::class,
        FolderEntity::class,
        PdfAnnotationEntity::class,
        DocumentNoteEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FolioDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun folderDao(): FolderDao
    abstract fun pdfAnnotationDao(): PdfAnnotationDao
    abstract fun documentNoteDao(): DocumentNoteDao

    companion object {
        @Volatile
        private var INSTANCE: FolioDatabase? = null

        /**
         * Destructive migration is intentionally disabled so schema updates
         * never silently wipe user documents, annotations, or notes.
         * Future schema bumps must supply explicit Room Migration objects.
         */
        fun getInstance(context: Context): FolioDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FolioDatabase::class.java,
                    "foliodesk_local.db"
                ).build()
                    .also { INSTANCE = it }
            }
    }
}
