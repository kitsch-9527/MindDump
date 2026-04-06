package com.example.minddump.feature.flashnote.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [FlashNoteEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MindDumpDatabase : RoomDatabase() {
    abstract fun flashNoteDao(): FlashNoteDao

    companion object {
        fun create(context: Context): MindDumpDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                MindDumpDatabase::class.java,
                "mind_dump.db"
            ).build()
    }
}
