package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [RemoteProfileEntity::class], version = 1, exportSchema = false)
abstract class BeamRemoteDatabase : RoomDatabase() {
    abstract fun remoteProfileDao(): RemoteProfileDao

    companion object {
        @Volatile
        private var INSTANCE: BeamRemoteDatabase? = null

        fun getInstance(context: Context): BeamRemoteDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BeamRemoteDatabase::class.java,
                    "beam_remote.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
