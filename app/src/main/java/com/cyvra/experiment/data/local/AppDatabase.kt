package com.cyvra.experiment.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ProtectedAppEntity::class, BlockedWebsiteEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun protectedAppDao(): ProtectedAppDao
    abstract fun blockedWebsiteDao(): BlockedWebsiteDao
}
