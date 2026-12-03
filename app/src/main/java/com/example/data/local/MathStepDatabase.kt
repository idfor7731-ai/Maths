package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [SolvedMathEntity::class], version = 1, exportSchema = false)
abstract class MathStepDatabase : RoomDatabase() {
    abstract fun solvedMathDao(): SolvedMathDao

    companion object {
        @Volatile
        private var INSTANCE: MathStepDatabase? = null

        fun getInstance(context: Context): MathStepDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MathStepDatabase::class.java,
                    "mathstep_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
