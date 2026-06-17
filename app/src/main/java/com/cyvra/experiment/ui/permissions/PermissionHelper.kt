package com.cyvra.experiment.ui.permissions

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.cyvra.experiment.service.InstallMonitorService

/**
 * Helper to check and request the required permissions for the Fake Crash feature.
 *
 * Required permissions:
 * 1. Accessibility Service — to detect when a protected app is opened
 * 2. Display Over Other Apps (Overlay) — to show the fake crash on top of other apps
 */
object PermissionHelper {

    /**
     * Check if our Accessibility Service is enabled in system settings.
     */
    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = am.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_GENERIC
        )
        val myComponent = ComponentName(context, InstallMonitorService::class.java)

        return enabledServices.any { serviceInfo ->
            serviceInfo.resolveInfo.serviceInfo.let {
                ComponentName(it.packageName, it.name) == myComponent
            }
        }
    }

    /**
     * Check if the app has overlay (draw over other apps) permission.
     */
    fun hasOverlayPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true // Not needed below M
        }
    }

    /**
     * Check if Camera permission is granted.
     */
    fun hasCameraPermission(context: Context): Boolean {
        return androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    /**
     * Open system Accessibility Settings so user can enable our service.
     */
    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Open Overlay permission settings for our app.
     */
    fun openOverlaySettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    /**
     * Returns true if ALL required permissions are granted.
     */
    fun areAllPermissionsGranted(context: Context): Boolean {
        return isAccessibilityServiceEnabled(context) && hasOverlayPermission(context)
    }
}
