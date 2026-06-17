package com.cyvra.experiment.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedWebsiteDao {
    @Query("SELECT * FROM blocked_websites ORDER BY id DESC")
    fun getAllWebsites(): Flow<List<BlockedWebsiteEntity>>

    @Query("SELECT domain FROM blocked_websites WHERE isEnabled = 1")
    suspend fun getEnabledDomains(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(website: BlockedWebsiteEntity)

    @Update
    suspend fun update(website: BlockedWebsiteEntity)

    @Delete
    suspend fun delete(website: BlockedWebsiteEntity)

    @Query("SELECT COUNT(*) FROM blocked_websites WHERE domain = :domain")
    suspend fun countByDomain(domain: String): Int
}
