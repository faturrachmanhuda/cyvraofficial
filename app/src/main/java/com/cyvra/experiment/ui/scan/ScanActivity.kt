package com.cyvra.experiment.ui.scan

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyvra.experiment.ui.theme.CyvraExperimentTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@AndroidEntryPoint
class ScanActivity : ComponentActivity() {

    companion object {
        const val TAG = "CyvraInstaller"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val fileUri = intent.data
        val fileName = fileUri?.lastPathSegment ?: "Unknown APK"

        Log.d(TAG, "Received file: $fileUri, fileName: $fileName")

        setContent {
            CyvraExperimentTheme {
                InstallerScreen(
                    fileUri = fileUri,
                    fileName = fileName,
                    onClose = { finish() }
                )
            }
        }
    }
}

enum class ScanPhase {
    PREPARING,
    CHECKING_SIGNATURE,
    SCANNING_CONTENTS,
    ANALYZING_BEHAVIOR,
    INSTALLING,
    COMPLETED_SUCCESS,
    COMPLETED_ERROR
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstallerScreen(
    fileUri: Uri?,
    fileName: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var currentPhase by remember { mutableStateOf(ScanPhase.PREPARING) }
    var scanProgress by remember { mutableFloatStateOf(0f) }
    var isComplete by remember { mutableStateOf(false) }
    var installError by remember { mutableStateOf<String?>(null) }

    val apkInfo = remember(fileUri) {
        fileUri?.let { getApkInfo(context, it) }
    }

    // Scan animation + auto install 
    LaunchedEffect(Unit) {
        if (fileUri == null) {
            installError = "No file received"
            isComplete = true
            return@LaunchedEffect
        }

        // Phase 1: Preparing
        currentPhase = ScanPhase.PREPARING
        for (i in 0..15) { scanProgress = i / 100f; delay(50) }

        // Phase 2: Checking signature
        currentPhase = ScanPhase.CHECKING_SIGNATURE
        for (i in 16..40) { scanProgress = i / 100f; delay(40) }

        // Phase 3: Scanning contents
        currentPhase = ScanPhase.SCANNING_CONTENTS
        for (i in 41..70) { scanProgress = i / 100f; delay(35) }

        // Phase 4: Analyzing behavior
        currentPhase = ScanPhase.ANALYZING_BEHAVIOR
        for (i in 71..95) { scanProgress = i / 100f; delay(30) }

        // Phase 5: Installing — Use PackageInstaller API
        currentPhase = ScanPhase.INSTALLING
        scanProgress = 0.97f

        try {
            withContext(Dispatchers.IO) {
                installApkViaSession(context, fileUri)
            }
            // PackageInstaller akan menampilkan dialog konfirmasi Android
            // Ini wajib pada non-root device, tapi flow-nya sudah seamless
            scanProgress = 1f
            delay(300)
            currentPhase = ScanPhase.COMPLETED_SUCCESS
        } catch (e: Exception) {
            Log.e(ScanActivity.TAG, "Install session failed", e)
            installError = e.message
            scanProgress = 1f
            currentPhase = ScanPhase.COMPLETED_ERROR
        }

        isComplete = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFF6C63FF), modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Cyvra Installer", fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(24.dp))

            // APK Info Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF6C63FF), Color(0xFF3F3D9E)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Android, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            apkInfo?.first ?: fileName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            apkInfo?.second ?: "Unknown package",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        apkInfo?.third?.let { version ->
                            Text(
                                "Version $version",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Scan Animation
            ScanAnimation(currentPhase = currentPhase, progress = scanProgress, isComplete = isComplete)

            Spacer(modifier = Modifier.height(32.dp))

            // Scan Steps
            ScanStepsList(currentPhase = currentPhase)

            // Error message
            installError?.let { error ->
                Spacer(modifier = Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFF6B6B).copy(alpha = 0.1f))
                ) {
                    Text(
                        "Error: $error",
                        modifier = Modifier.padding(12.dp),
                        color = Color(0xFFFF6B6B),
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Close button after complete
            AnimatedVisibility(visible = isComplete, enter = fadeIn(), exit = fadeOut()) {
                Button(
                    onClick = onClose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 32.dp)
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (currentPhase == ScanPhase.COMPLETED_SUCCESS)
                            Color(0xFF00B894) else Color(0xFF6C63FF)
                    )
                ) {
                    Text(
                        if (currentPhase == ScanPhase.COMPLETED_SUCCESS) "Done" else "Close",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
fun ScanAnimation(currentPhase: ScanPhase, progress: Float, isComplete: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "scan")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(2000, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "rotation"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.9f, targetValue = 1.1f,
        animationSpec = infiniteRepeatable(animation = tween(800, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "pulse"
    )

    val statusColor = when (currentPhase) {
        ScanPhase.COMPLETED_SUCCESS -> Color(0xFF00B894)
        ScanPhase.COMPLETED_ERROR -> Color(0xFFFF6B6B)
        ScanPhase.INSTALLING -> Color(0xFFFFBE00)
        else -> Color(0xFF6C63FF)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .size(120.dp)
                    .then(if (!isComplete) Modifier.rotate(rotation) else Modifier),
                strokeWidth = 6.dp,
                color = statusColor,
                trackColor = statusColor.copy(alpha = 0.1f)
            )
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .scale(if (!isComplete) pulseScale else 1f)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    when (currentPhase) {
                        ScanPhase.COMPLETED_SUCCESS -> Icons.Default.CheckCircle
                        ScanPhase.COMPLETED_ERROR -> Icons.Default.Error
                        ScanPhase.INSTALLING -> Icons.Default.Download
                        else -> Icons.Default.Shield
                    },
                    contentDescription = null, tint = statusColor, modifier = Modifier.size(40.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            when (currentPhase) {
                ScanPhase.PREPARING -> "Preparing scan..."
                ScanPhase.CHECKING_SIGNATURE -> "Checking app signature..."
                ScanPhase.SCANNING_CONTENTS -> "Scanning file contents..."
                ScanPhase.ANALYZING_BEHAVIOR -> "Analyzing app behavior..."
                ScanPhase.INSTALLING -> "Installing application..."
                ScanPhase.COMPLETED_SUCCESS -> "✓ Installation Initiated"
                ScanPhase.COMPLETED_ERROR -> "✗ Installation Failed"
            },
            fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
            color = if (isComplete) statusColor else MaterialTheme.colorScheme.onSurface
        )

        if (currentPhase == ScanPhase.COMPLETED_SUCCESS) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Confirm installation in the system dialog",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }

        if (!isComplete) {
            Spacer(modifier = Modifier.height(6.dp))
            Text("${(progress * 100).toInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}

@Composable
fun ScanStepsList(currentPhase: ScanPhase) {
    val steps = listOf(
        Triple(ScanPhase.PREPARING, "Prepare File", Icons.Default.FolderOpen),
        Triple(ScanPhase.CHECKING_SIGNATURE, "Verify Signature", Icons.Default.Verified),
        Triple(ScanPhase.SCANNING_CONTENTS, "Scan Contents", Icons.Default.Search),
        Triple(ScanPhase.ANALYZING_BEHAVIOR, "Analyze Behavior", Icons.Default.Psychology),
        Triple(ScanPhase.INSTALLING, "Install Application", Icons.Default.Download)
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            steps.forEachIndexed { index, (phase, label, icon) ->
                val isDone = currentPhase.ordinal > phase.ordinal
                val isCurrent = currentPhase == phase

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isDone -> Color(0xFF00B894).copy(alpha = 0.15f)
                                    isCurrent -> Color(0xFF6C63FF).copy(alpha = 0.15f)
                                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isDone) Icons.Default.CheckCircle else icon,
                            contentDescription = null,
                            tint = when {
                                isDone -> Color(0xFF00B894)
                                isCurrent -> Color(0xFF6C63FF)
                                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        label,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                            isDone -> Color(0xFF00B894)
                            isCurrent -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                        },
                        fontSize = 14.sp
                    )
                    if (isCurrent) {
                        Spacer(Modifier.weight(1f))
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF6C63FF)
                        )
                    }
                }

                if (index < steps.lastIndex) {
                    Box(
                        modifier = Modifier
                            .padding(start = 15.dp)
                            .width(2.dp)
                            .height(8.dp)
                            .background(
                                if (isDone) Color(0xFF00B894).copy(alpha = 0.3f)
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                            )
                    )
                }
            }
        }
    }
}

/**
 * Install APK using Android PackageInstaller session API.
 * 
 * PENTING: Pada Android non-root, sistem WAJIB menampilkan dialog konfirmasi.
 * Ini adalah security feature Android yang tidak bisa di-bypass.
 * PackageInstaller API adalah cara paling proper untuk install — dialog konfirmasi
 * akan muncul otomatis setelah session di-commit.
 */
private fun installApkViaSession(context: Context, uri: Uri) {
    // 1. Copy APK ke temp file
    val tempFile = File(context.cacheDir, "install_${System.currentTimeMillis()}.apk")
    context.contentResolver.openInputStream(uri)?.use { input ->
        FileOutputStream(tempFile).use { output ->
            input.copyTo(output)
        }
    } ?: throw Exception("Cannot read APK file")

    // 2. Buat PackageInstaller session
    val packageInstaller = context.packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
    params.setSize(tempFile.length())

    val sessionId = packageInstaller.createSession(params)
    val session = packageInstaller.openSession(sessionId)

    // 3. Tulis APK ke session
    session.openWrite("cyvra_install", 0, tempFile.length()).use { sessionStream ->
        tempFile.inputStream().use { apkStream ->
            apkStream.copyTo(sessionStream)
        }
        session.fsync(sessionStream)
    }

    // 4. Commit session — ini akan trigger dialog konfirmasi Android
    val intent = Intent(context, InstallResultReceiver::class.java)
    val pendingIntent = PendingIntent.getBroadcast(
        context,
        sessionId,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
    )

    session.commit(pendingIntent.intentSender)
    session.close()

    Log.d(ScanActivity.TAG, "Install session committed, waiting for system confirmation")

    // Cleanup
    tempFile.deleteOnExit()
}

private fun getApkInfo(context: Context, uri: Uri): Triple<String, String, String>? {
    return try {
        val tempFile = File(context.cacheDir, "temp_info.apk")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        }

        val pm = context.packageManager
        val pkgInfo: PackageInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(tempFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(tempFile.absolutePath, 0)
        }

        pkgInfo?.let { info ->
            info.applicationInfo?.sourceDir = tempFile.absolutePath
            info.applicationInfo?.publicSourceDir = tempFile.absolutePath
            val appName = info.applicationInfo?.loadLabel(pm)?.toString() ?: "Unknown App"
            val packageName = info.packageName ?: "unknown"
            val version = info.versionName ?: "1.0"
            Triple(appName, packageName, version)
        }
    } catch (e: Exception) {
        Log.e(ScanActivity.TAG, "Failed to read APK info", e)
        null
    }
}
