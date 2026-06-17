package com.cyvra.experiment.data.repository

import com.cyvra.experiment.data.local.GesturePreferences
import com.cyvra.experiment.data.local.ProtectedAppDao
import com.cyvra.experiment.data.local.ProtectedAppEntity
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProtectedAppRepository @Inject constructor(
    private val dao: ProtectedAppDao,
    val gesturePreferences: GesturePreferences
) {
    suspend fun getProtectedApp(packageName: String): ProtectedAppEntity? {
        return dao.getProtectedApp(packageName)
    }

    suspend fun toggleFakeCrash(packageName: String, appName: String): Boolean {
        val existing = dao.getProtectedApp(packageName)
        val newValue = !(existing?.isProtected ?: false)
        
        val newEntity = if (existing == null) {
            ProtectedAppEntity(packageName = packageName, appName = appName, isProtected = true, isLocked = false)
        } else {
            existing.copy(isProtected = newValue)
        }

        saveOrDelete(newEntity)
        return newValue
    }

    suspend fun toggleAppLock(packageName: String, appName: String): Boolean {
        val existing = dao.getProtectedApp(packageName)
        val newValue = !(existing?.isLocked ?: false)

        val newEntity = if (existing == null) {
            ProtectedAppEntity(packageName = packageName, appName = appName, isProtected = false, isLocked = true)
        } else {
            existing.copy(isLocked = newValue)
        }

        saveOrDelete(newEntity)
        return newValue
    }

    private suspend fun saveOrDelete(entity: ProtectedAppEntity) {
        if (!entity.isProtected && !entity.isLocked) {
            dao.deleteProtectedApp(entity)
        } else {
            dao.insertProtectedApp(entity) // Insert or Update
        }
    }
}
