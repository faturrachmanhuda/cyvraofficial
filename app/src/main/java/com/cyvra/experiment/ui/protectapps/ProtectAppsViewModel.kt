package com.cyvra.experiment.ui.protectapps

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cyvra.experiment.data.local.LockPreferences
import com.cyvra.experiment.data.repository.ProtectedAppRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProtectAppsViewModel @Inject constructor(
    application: Application,
    private val repository: ProtectedAppRepository
) : AndroidViewModel(application) {

    private val _apps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val apps: StateFlow<List<InstalledAppInfo>> = _apps.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val lockPrefs = LockPreferences(application)

    // Gesture settings flows
    private val _gestureType = MutableStateFlow(repository.gesturePreferences.gestureType)
    val gestureType: StateFlow<String> = _gestureType.asStateFlow()

    private val _volumeHoldDuration = MutableStateFlow(repository.gesturePreferences.volumeHoldDuration)
    val volumeHoldDuration: StateFlow<Int> = _volumeHoldDuration.asStateFlow()

    private val _tapCount = MutableStateFlow(repository.gesturePreferences.tapCount)
    val tapCount: StateFlow<Int> = _tapCount.asStateFlow()
    
    private var allApps: List<InstalledAppInfo> = emptyList()

    init {
        loadInstalledApps()
    }

    private fun loadInstalledApps() {
        viewModelScope.launch {
            _isLoading.value = true
            
            val pm = getApplication<Application>().packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
            val ownPackage = getApplication<Application>().packageName

            val uniqueApps = mutableListOf<InstalledAppInfo>()
            val seenPackages = mutableSetOf<String>()

            for (resolveInfo in resolveInfos) {
                val packageName = resolveInfo.activityInfo.packageName
                if (packageName == ownPackage || seenPackages.contains(packageName)) continue
                
                seenPackages.add(packageName)
                
                val appName = resolveInfo.loadLabel(pm).toString()
                val entity = repository.getProtectedApp(packageName)
                
                uniqueApps.add(
                    InstalledAppInfo(
                        appName = appName,
                        packageName = packageName,
                        isProtected = entity?.isProtected == true,
                        isLocked = entity?.isLocked == true
                    )
                )
            }

            allApps = uniqueApps.sortedWith(
                compareByDescending<InstalledAppInfo> { it.isProtected || it.isLocked }
                    .thenBy { it.appName }
            )

            applyFilters()
            _isLoading.value = false
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
        applyFilters()
    }

    private fun applyFilters() {
        val query = _searchQuery.value.lowercase()
        if (query.isBlank()) {
            _apps.value = allApps
        } else {
            _apps.value = allApps.filter {
                it.appName.lowercase().contains(query) || 
                it.packageName.lowercase().contains(query)
            }
        }
    }

    fun toggleFakeCrash(packageName: String, appName: String) {
        viewModelScope.launch {
            repository.toggleFakeCrash(packageName, appName)
            loadInstalledApps()
        }
    }
    
    fun hasPin(): Boolean {
        return lockPrefs.isPinSet()
    }

    fun onLockToggle(packageName: String, appName: String): Boolean {
        if (!lockPrefs.isPinSet()) {
            return false 
        }
        
        viewModelScope.launch {
            repository.toggleAppLock(packageName, appName)
            loadInstalledApps()
        }
        return true
    }

    fun setGestureType(type: String) {
        repository.gesturePreferences.gestureType = type
        _gestureType.value = type
    }
    
    fun setVolumeHoldDuration(seconds: Int) {
        repository.gesturePreferences.volumeHoldDuration = seconds
        _volumeHoldDuration.value = seconds
    }
    
    fun setTapCount(count: Int) {
        repository.gesturePreferences.tapCount = count
        _tapCount.value = count
    }
}
