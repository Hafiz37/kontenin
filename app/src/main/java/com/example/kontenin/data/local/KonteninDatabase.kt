package com.example.kontenin.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [JobEntity::class], version = 1, exportSchema = true)
abstract class KonteninDatabase : RoomDatabase() {
    abstract fun jobDao(): JobDao
}
