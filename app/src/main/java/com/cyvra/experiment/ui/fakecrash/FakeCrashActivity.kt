package com.cyvra.experiment.ui.fakecrash

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.cyvra.experiment.data.local.GesturePreferences
import com.cyvra.experiment.service.InstallMonitorService

class FakeCrashActivity : Activity() {

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_APP_NAME = "extra_app_name"

        fun createIntent(
            context: Context,
            packageName: String,
            appName: String
        ): Intent {
            return Intent(context, FakeCrashActivity::class.java).apply {
                putExtra(EXTRA_PACKAGE_NAME, packageName)
                putExtra(EXTRA_APP_NAME, appName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
            }
        }
    }

    private lateinit var gesturePreferences: GesturePreferences
    private var targetPackageName: String = ""
    private var targetAppName: String = ""

    // Gesture tracking variables
    private var tapCount = 0
    private var lastTapTime = 0L
    private var volumeDownPressTime = 0L
    private var volumeHoldTimer: CountDownTimer? = null
    private var backPressCount = 0
    private var lastBackPressTime = 0L
    private var multiFingerStartY = 0f
    private var isMultiFingerTouch = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gesturePreferences = GesturePreferences(applicationContext)

        targetPackageName = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: ""
        targetAppName = intent.getStringExtra(EXTRA_APP_NAME) ?: ""

        // Force-stop target app agar splash screen dan proses tidak blink di bawah overlay
        forceStopTargetApp()

        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window.apply {
            setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            setBackgroundDrawableResource(android.R.color.transparent)
            addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
            addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                attributes = attributes.apply {
                    blurBehindRadius = 25
                }
            }
        }

        buildGlassmorphismUI()
    }

    /**
     * Force-stop target app agar tidak bisa memunculkan splash screen
     * atau melakukan transisi activity di bawah overlay.
     */
    private fun forceStopTargetApp() {
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            am?.killBackgroundProcesses(targetPackageName)
            Log.d("FakeCrash", "Force-stopped: $targetPackageName")
        } catch (e: Exception) {
            Log.e("FakeCrash", "Failed to force-stop $targetPackageName", e)
        }
    }

    private fun buildGlassmorphismUI() {
        val density = resources.displayMetrics.density

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#A0202020"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // Important: Don't set OnClickListener on root, let dispatchTouchEvent handle gestures
        }

        val dialogCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val glassBg = GradientDrawable().apply {
                setColor(Color.parseColor("#CCF0F0F0")) // Frosted white
                cornerRadius = 28f * density
                setStroke((1 * density).toInt(), Color.parseColor("#40FFFFFF"))
            }
            background = glassBg
            val hPad = (24 * density).toInt()
            val vPad = (24 * density).toInt()
            setPadding(hPad, vPad, hPad, vPad)
            val dialogWidth = (300 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(
                dialogWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER
            }
            elevation = 12f * density
        }

        val titleText = TextView(this).apply {
            text = "$targetAppName isn't responding"
            setTextColor(Color.parseColor("#1A1A1A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        dialogCard.addView(titleText)

        dialogCard.addView(createSpacer((14 * density).toInt()))

        val messageText = TextView(this).apply {
            text = "Do you want to close it?\nYou can also wait for it to respond."
            setTextColor(Color.parseColor("#555555"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setLineSpacing(0f, 1.3f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        dialogCard.addView(messageText)

        dialogCard.addView(createSpacer((28 * density).toInt()))

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val waitBtn = Button(this).apply {
            text = "Wait"
            setTextColor(Color.parseColor("#1976D2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = 20f * density
            }
            val hPad = (16 * density).toInt()
            val vPad = (10 * density).toInt()
            setPadding(hPad, vPad, hPad, vPad)
            setOnClickListener {
                // Wait does nothing
            }
        }
        btnRow.addView(waitBtn)

        val closeBtn = Button(this).apply {
            text = "Close app"
            setTextColor(Color.parseColor("#1976D2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = 20f * density
            }
            val hPad = (16 * density).toInt()
            val vPad = (10 * density).toInt()
            setPadding(hPad, vPad, hPad, vPad)
            setOnClickListener {
                closeAppAndGoHome()
            }
        }
        btnRow.addView(closeBtn)

        dialogCard.addView(btnRow)
        rootLayout.addView(dialogCard)
        setContentView(rootLayout)
    }

    private fun createSpacer(height: Int): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                height
            )
        }
    }

    private fun closeAppAndGoHome() {
        // Force-stop the target app
        forceStopTargetApp()

        // 1. Go to Home Screen immediately
        val startMain = Intent(Intent.ACTION_MAIN)
        startMain.addCategory(Intent.CATEGORY_HOME)
        startMain.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        startActivity(startMain)

        // 2. Kill this fake activity
        finishAndRemoveTask()
    }

    /**
     * Use dispatchTouchEvent instead of onTouchEvent.
     * This intercepts touch events BEFORE they reach any view (even buttons),
     * ensuring gestures work anywhere on the screen.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // Detect gestures
        when (gesturePreferences.gestureType) {
            GesturePreferences.GESTURE_TRIPLE_TAP -> handleTapGesture(ev)
            GesturePreferences.GESTURE_SWIPE_UP_THREE_FINGERS -> handleThreeFingerSwipe(ev)
        }
        // Pass event down so buttons still work interactively
        return super.dispatchTouchEvent(ev)
    }

    private fun handleTapGesture(event: MotionEvent) {
        if (event.action == MotionEvent.ACTION_DOWN) {
            val now = System.currentTimeMillis()
            if (now - lastTapTime < 500) {
                tapCount++
            } else {
                tapCount = 1
            }
            lastTapTime = now

            if (tapCount >= gesturePreferences.tapCount) {
                tapCount = 0
                unlockAndLaunchApp()
            }
        }
    }

    private fun handleThreeFingerSwipe(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> {
                // Check if we hit 3 fingers
                if (event.pointerCount == 3) {
                    isMultiFingerTouch = true
                    // Initialize start Y from the first pointer
                    multiFingerStartY = event.getY(0)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (isMultiFingerTouch && event.pointerCount >= 3) {
                    val currentY = event.getY(0)
                    val deltaY = multiFingerStartY - currentY // Positive if swiping UP

                    // Swipe up detected (> 150px threshold)
                    if (deltaY > 150) {
                        isMultiFingerTouch = false
                        unlockAndLaunchApp()
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isMultiFingerTouch = false
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return super.dispatchKeyEvent(event)

        val gestureType = gesturePreferences.gestureType

        if (gestureType == GesturePreferences.GESTURE_VOLUME_DOWN_HOLD) {
            if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                when (event.action) {
                    KeyEvent.ACTION_DOWN -> {
                        if (event.repeatCount == 0) {
                            volumeDownPressTime = System.currentTimeMillis()
                            val requiredMs = gesturePreferences.volumeHoldDuration * 1000L
                            volumeHoldTimer?.cancel()
                            volumeHoldTimer = object : CountDownTimer(requiredMs, requiredMs) {
                                override fun onTick(millisUntilFinished: Long) {}
                                override fun onFinish() { unlockAndLaunchApp() }
                            }.start()
                        }
                        return true
                    }
                    KeyEvent.ACTION_UP -> {
                        volumeDownPressTime = 0L
                        volumeHoldTimer?.cancel()
                        volumeHoldTimer = null
                        return true
                    }
                }
            }
            if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) return true
        }

        if (gestureType == GesturePreferences.GESTURE_DOUBLE_TAP_BACK) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    val now = System.currentTimeMillis()
                    if (now - lastBackPressTime < 400) {
                        backPressCount++
                    } else {
                        backPressCount = 1
                    }
                    lastBackPressTime = now
                    if (backPressCount >= 2) {
                        backPressCount = 0
                        unlockAndLaunchApp()
                    }
                }
                return true // Consume DOWN and UP
            }
        }

        if (event.keyCode == KeyEvent.KEYCODE_BACK) return true

        return super.dispatchKeyEvent(event)
    }

    private fun unlockAndLaunchApp() {
        if (targetPackageName.isNotBlank()) {
            // Authorize fake crash layer
            InstallMonitorService.authorizedPackages.add(InstallMonitorService.AUTH_PREFIX_FAKE_CRASH + targetPackageName)
            
            // Reset blocking state AND debounce so service can re-trigger for Lock layer
            InstallMonitorService.currentlyBlockingPackage = null
            InstallMonitorService.resetDebounce()

            val launchIntent = packageManager.getLaunchIntentForPackage(targetPackageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(launchIntent)
            }
        }
        finishAndRemoveTask()
    }

    @Deprecated("Deprecated in API level, but needed to block back")
    override fun onBackPressed() {
        // Block
    }


    // TIDAK ada onUserLeaveHint di sini!
    // Dihapus karena menyebabkan infinite loop:
    // activity finish -> service detect -> launch lagi -> crash


    override fun onDestroy() {
        volumeHoldTimer?.cancel()
        if (InstallMonitorService.currentlyBlockingPackage == targetPackageName) {
            InstallMonitorService.currentlyBlockingPackage = null
        }
        super.onDestroy()
    }
}
