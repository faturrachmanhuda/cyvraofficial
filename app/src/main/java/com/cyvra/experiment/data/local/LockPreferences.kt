package com.cyvra.experiment.data.local

import android.content.Context
import android.content.SharedPreferences

class LockPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("cyvra_lock_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_PIN = "app_lock_pin"
    }

    // Save PIN (4-6 digits)
    fun savePin(pin: String) {
        android.util.Log.d("LockPrefs", "Saving new PIN code")
        prefs.edit().putString(KEY_PIN, pin).apply()
    }

    fun getPin(): String? {
        return prefs.getString(KEY_PIN, null)
    }

    fun isPinSet(): Boolean {
        return getPin() != null
    }

    fun clearPin() {
        prefs.edit().remove(KEY_PIN).apply()
    }
}
