package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [StoreProfileEntity::class, TransactionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class StrukKuDatabase : RoomDatabase() {
    abstract fun storeProfileDao(): StoreProfileDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        @Volatile
        private var INSTANCE: StrukKuDatabase? = null

        fun getInstance(context: Context): StrukKuDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    StrukKuDatabase::class.java,
                    "strukku_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
