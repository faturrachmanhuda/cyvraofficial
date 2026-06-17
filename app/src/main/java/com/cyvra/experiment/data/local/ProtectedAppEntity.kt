package com.cyvra.experiment.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "protected_apps")
data class ProtectedAppEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val isProtected: Boolean = true,
    val isLocked: Boolean = false
)
