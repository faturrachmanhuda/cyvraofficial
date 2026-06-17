package com.cyvra.experiment.ui.lock

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.cyvra.experiment.data.local.LockPreferences
import com.cyvra.experiment.service.InstallMonitorService
import com.cyvra.experiment.ui.camera.CameraHelper
import com.cyvra.experiment.ui.theme.CyvraExperimentTheme
import kotlinx.coroutines.delay

class LockActivity : ComponentActivity() {

    private lateinit var lockPrefs: LockPreferences
    private var cameraHelper: CameraHelper? = null
    private var targetPackageName: String = ""
    private var targetAppName: String = ""

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_pkg"
        const val EXTRA_APP_NAME = "extra_name"

        fun createIntent(context: Context, pkg: String, name: String): Intent {
            return Intent(context, LockActivity::class.java).apply {
                putExtra(EXTRA_PACKAGE_NAME, pkg)
                putExtra(EXTRA_APP_NAME, name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lockPrefs = LockPreferences(this)

        targetPackageName = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: ""
        targetAppName = intent.getStringExtra(EXTRA_APP_NAME) ?: "Protected App"

        Log.d("LockActivity", "Starting Lock for: $targetPackageName ($targetAppName)")

        // Initialize Camera for stealth capture (safe)
        try {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
                cameraHelper = CameraHelper(this, this)
                cameraHelper?.startCamera()
            }
        } catch (e: Exception) {
            Log.e("LockActivity", "Camera init failed", e)
        }

        setContent {
            CyvraExperimentTheme {
                LockScreen(
                    appName = targetAppName,
                    lockPrefs = lockPrefs,
                    onCorrectPin = { unlockAndLaunch() },
                    onWrongPin = { attempts ->
                        Log.d("LockActivity", "Wrong PIN attempt #$attempts")
                        if (attempts >= 3 && attempts % 3 == 0) {
                            takeIntruderSelfie()
                        }
                    },
                    onClose = { closeAppAndGoHome() }
                )
            }
        }
    }

    private fun unlockAndLaunch() {
        if (targetPackageName.isNotBlank()) {
            // Authorize lock layer
            InstallMonitorService.authorizedPackages.add(
                InstallMonitorService.AUTH_PREFIX_LOCK + targetPackageName
            )
            
            // Reset blocking state AND debounce so app can launch freely
            InstallMonitorService.currentlyBlockingPackage = null
            InstallMonitorService.resetDebounce()

            val launchIntent = packageManager.getLaunchIntentForPackage(targetPackageName)
            launchIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            launchIntent?.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(launchIntent)
        }
        finishAndRemoveTask()
    }

    private fun closeAppAndGoHome() {
        InstallMonitorService.currentlyBlockingPackage = null
        startActivity(Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        })
        finishAndRemoveTask()
    }

    private fun takeIntruderSelfie() {
        try {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
                Log.d("LockActivity", "Taking intruder selfie...")
                cameraHelper?.takePhoto(targetPackageName)
                Toast.makeText(this, "📸 Intruder photo captured!", Toast.LENGTH_SHORT).show()
            } else {
                Log.w("LockActivity", "Camera permission not granted for selfie")
            }
        } catch (e: Exception) {
            Log.e("LockActivity", "Selfie failed", e)
        }
    }

    @Deprecated("Deprecated in API level")
    override fun onBackPressed() {
        closeAppAndGoHome()
    }

    // TIDAK ada onUserLeaveHint di sini!
    // onUserLeaveHint menyebabkan infinite loop karena:
    // Toast/vibration -> Android menganggap user leaving -> activity finish ->
    // service detect protected app -> launch lock lagi -> loop -> crash

    override fun onDestroy() {
        if (InstallMonitorService.currentlyBlockingPackage == targetPackageName) {
            InstallMonitorService.currentlyBlockingPackage = null
        }
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockScreen(
    appName: String,
    lockPrefs: LockPreferences,
    onCorrectPin: () -> Unit,
    onWrongPin: (Int) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var inputPin by remember { mutableStateOf("") }
    var shakeAnimation by remember { mutableStateOf(false) }
    var wrongAttempts by remember { mutableStateOf(0) }

    // Safe vibrator access
    val vibrator = remember {
        try {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } catch (e: Exception) {
            null
        }
    }
    val correctPin = remember { lockPrefs.getPin() }

    fun verifyPin(pin: String) {
        Log.d("LockScreen", "Verifying PIN. HasPin: ${correctPin != null}, Input: $pin")
        if (correctPin != null && pin == correctPin) {
            onCorrectPin()
        } else {
            inputPin = ""
            wrongAttempts++
            shakeAnimation = true

            // Safe haptic feedback
            try {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(50)
                }
            } catch (_: Exception) {}

            // Kirim callback setiap salah, biarkan Activity yang handle threshold
            onWrongPin(wrongAttempts)
        }
    }

    LaunchedEffect(shakeAnimation) {
        if (shakeAnimation) {
            delay(500)
            shakeAnimation = false
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = Color(0xFF6C63FF)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Cyvra", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        containerColor = Color(0xE6101010)
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Info
                Text("This application is locked", color = Color.Gray, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    appName,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(48.dp))

                // PIN Dots Display
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.offset(x = if (shakeAnimation) 10.dp else 0.dp)
                ) {
                    repeat(4) { index ->
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(
                                    if (index < inputPin.length) Color.White
                                    else Color.Gray.copy(alpha = 0.3f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (shakeAnimation) Color.Red else Color.Transparent,
                                    shape = CircleShape
                                )
                        )
                    }
                }

                if (shakeAnimation) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "Incorrect PIN",
                        color = Color.Red,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Spacer(modifier = Modifier.height(29.dp))
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Numpad Grid
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("", "0", "DEL")
                    )

                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                            row.forEach { key ->
                                NumpadButton(
                                    text = key,
                                    onClick = {
                                        if (key == "DEL") {
                                            if (inputPin.isNotEmpty()) inputPin = inputPin.dropLast(1)
                                        } else if (key.isNotEmpty()) {
                                            if (inputPin.length < 4) {
                                                inputPin += key
                                                if (inputPin.length == 4) {
                                                    verifyPin(inputPin)
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                TextButton(onClick = onClose) {
                    Text(
                        "FORGET PIN?",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun NumpadButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(
                if (text.isEmpty()) Color.Transparent
                else Color.White.copy(alpha = 0.1f)
            )
            .clickable(enabled = text.isNotEmpty()) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (text == "DEL") {
            Icon(
                Icons.AutoMirrored.Filled.Backspace,
                contentDescription = "Delete",
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        } else {
            Text(
                text,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
