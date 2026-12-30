package com.knotit.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        EventEntity::class,
        KnotLogEntity::class,
        KnotPhotoEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class KnotDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun knotLogDao(): KnotLogDao
    abstract fun knotPhotoDao(): KnotPhotoDao

    companion object {
        const val DATABASE_NAME = "knotit.db"

        fun create(context: Context): KnotDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                KnotDatabase::class.java,
                DATABASE_NAME
            )
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}
