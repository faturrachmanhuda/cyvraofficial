package com.cyvra.experiment.ui.webblocker

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cyvra.experiment.data.local.BlockedWebsiteDao
import com.cyvra.experiment.data.local.BlockedWebsiteEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WebBlockerViewModel @Inject constructor(
    application: Application,
    private val dao: BlockedWebsiteDao
) : AndroidViewModel(application) {

    val websites: StateFlow<List<BlockedWebsiteEntity>> = dao.getAllWebsites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inputDomain = MutableStateFlow("")
    val errorMessage = MutableStateFlow<String?>(null)

    fun onDomainInputChange(value: String) {
        inputDomain.value = value
        errorMessage.value = null
    }

    fun addWebsite() {
        val raw = inputDomain.value.trim().lowercase()
        if (raw.isBlank()) {
            errorMessage.value = "Please enter a domain"
            return
        }

        // Clean domain — remove protocol and path
        val domain = raw
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .split("/").first()
            .trim()

        if (!domain.contains(".") || domain.length < 4) {
            errorMessage.value = "Invalid domain format (e.g. facebook.com)"
            return
        }

        viewModelScope.launch {
            val exists = dao.countByDomain(domain)
            if (exists > 0) {
                errorMessage.value = "Domain already in list"
                return@launch
            }

            dao.insert(BlockedWebsiteEntity(domain = domain))
            inputDomain.value = ""
            errorMessage.value = null
        }
    }

    fun toggleWebsite(website: BlockedWebsiteEntity) {
        viewModelScope.launch {
            dao.update(website.copy(isEnabled = !website.isEnabled))
        }
    }

    fun deleteWebsite(website: BlockedWebsiteEntity) {
        viewModelScope.launch {
            dao.delete(website)
        }
    }
}
