package com.cyvra.experiment.ui.scan

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import android.widget.Toast

/**
 * Receives the result of the PackageInstaller session.
 * Handles: success, user confirmation needed, and failures.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""

        Log.d("CyvraInstaller", "Install result: status=$status, message=$message")

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Android requires user confirmation — launch the system's confirmation dialog
                @Suppress("DEPRECATION")
                val confirmIntent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        context.startActivity(confirmIntent)
                        Log.d("CyvraInstaller", "Launched system install confirmation dialog")
                    } catch (e: Exception) {
                        Log.e("CyvraInstaller", "Failed to launch confirm dialog", e)
                        Toast.makeText(context, "Please confirm installation", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Log.w("CyvraInstaller", "No confirm intent available")
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                Log.d("CyvraInstaller", "Installation successful!")
                Toast.makeText(context, "✅ App installed successfully!", Toast.LENGTH_SHORT).show()
            }

            PackageInstaller.STATUS_FAILURE,
            PackageInstaller.STATUS_FAILURE_ABORTED,
            PackageInstaller.STATUS_FAILURE_BLOCKED,
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID,
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                Log.e("CyvraInstaller", "Installation failed: status=$status, msg=$message")
                val errorMsg = when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> "Installation cancelled"
                    PackageInstaller.STATUS_FAILURE_BLOCKED -> "Installation blocked by device policy"
                    PackageInstaller.STATUS_FAILURE_CONFLICT -> "Conflicting package already installed"
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "Incompatible with this device"
                    PackageInstaller.STATUS_FAILURE_INVALID -> "Invalid APK file"
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage space"
                    else -> "Installation failed"
                }
                Toast.makeText(context, "❌ $errorMsg", Toast.LENGTH_LONG).show()
            }

            else -> {
                Log.w("CyvraInstaller", "Unknown install status: $status")
            }
        }
    }
}
