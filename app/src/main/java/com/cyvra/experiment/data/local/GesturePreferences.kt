package com.cyvra.experiment.data.local

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages gesture settings stored in SharedPreferences.
 *
 * Supported gesture types:
 *  - TRIPLE_TAP: Tap the screen 3 times quickly
 *  - VOLUME_DOWN_HOLD: Hold volume down for N seconds
 *  - DOUBLE_TAP_BACK: Press back button twice quickly
 *  - SWIPE_UP_THREE_FINGERS: Swipe up with 3 fingers
 */
@Singleton
class GesturePreferences @Inject constructor(
    @ApplicationContext context: Context
) {
    companion object {
        private const val PREF_NAME = "cyvra_gesture_prefs"
        private const val KEY_GESTURE_TYPE = "gesture_type"
        private const val KEY_VOLUME_HOLD_DURATION = "volume_hold_duration"
        private const val KEY_TAP_COUNT = "tap_count"
        const val GESTURE_TRIPLE_TAP = "TRIPLE_TAP"
        const val GESTURE_VOLUME_DOWN_HOLD = "VOLUME_DOWN_HOLD"
        const val GESTURE_DOUBLE_TAP_BACK = "DOUBLE_TAP_BACK"
        const val GESTURE_SWIPE_UP_THREE_FINGERS = "SWIPE_UP_THREE_FINGERS"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    var gestureType: String
        get() = prefs.getString(KEY_GESTURE_TYPE, GESTURE_TRIPLE_TAP) ?: GESTURE_TRIPLE_TAP
        set(value) = prefs.edit().putString(KEY_GESTURE_TYPE, value).apply()

    /** Duration in seconds the user must hold volume down (default 3s) */
    var volumeHoldDuration: Int
        get() = prefs.getInt(KEY_VOLUME_HOLD_DURATION, 3)
        set(value) = prefs.edit().putInt(KEY_VOLUME_HOLD_DURATION, value).apply()

    /** Number of taps required for TRIPLE_TAP gesture (default 3) */
    var tapCount: Int
        get() = prefs.getInt(KEY_TAP_COUNT, 3)
        set(value) = prefs.edit().putInt(KEY_TAP_COUNT, value).apply()
}
