package com.cyvra.experiment.ui.protectapps

import android.content.pm.ApplicationInfo

/**
 * Represents an installed app in the UI list with its protection status.
 */
data class InstalledAppInfo(
    val appName: String,
    val packageName: String,
    val isProtected: Boolean = false,
    val isLocked: Boolean = false,
    val isSystemApp: Boolean = false
)
