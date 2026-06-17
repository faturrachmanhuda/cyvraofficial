package com.cyvra.experiment.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "blocked_websites")
data class BlockedWebsiteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val domain: String,
    val isEnabled: Boolean = true
)
