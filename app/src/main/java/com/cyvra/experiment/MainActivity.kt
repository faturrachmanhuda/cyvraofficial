package com.cyvra.experiment

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.cyvra.experiment.ui.permissions.PermissionHelper
import com.cyvra.experiment.ui.permissions.PermissionsScreen
import com.cyvra.experiment.ui.protectapps.GestureSettingsScreen
import com.cyvra.experiment.ui.protectapps.ProtectAppsScreen
import com.cyvra.experiment.ui.protectapps.ProtectAppsViewModel
import com.cyvra.experiment.ui.webblocker.WebBlockerScreen
import com.cyvra.experiment.ui.webblocker.WebBlockerViewModel
import com.cyvra.experiment.ui.theme.CyvraExperimentTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CyvraExperimentTheme {
                CyvraNavHost()
            }
        }
    }
}

@Composable
fun CyvraNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "home"
    ) {
        composable("home") {
            HomeScreen(
                onNavigateToProtectApps = { navController.navigate("protect_apps") },
                onNavigateToPermissions = { navController.navigate("permissions") },
                onNavigateToWebBlocker = { navController.navigate("web_blocker") }
            )
        }
        composable("protect_apps") {
            val viewModel: ProtectAppsViewModel = hiltViewModel()
            ProtectAppsScreen(
                viewModel = viewModel,
                onNavigateToGestureSettings = { navController.navigate("gesture_settings") },
                onNavigateToPinSetup = { navController.navigate("pin_setup") },
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable("gesture_settings") {
            val parentEntry = remember(navController) {
                navController.getBackStackEntry("protect_apps")
            }
            val viewModel: ProtectAppsViewModel = hiltViewModel(parentEntry)
            GestureSettingsScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToPinSetup = { navController.navigate("pin_setup") }
            )
        }
        composable("pin_setup") {
            com.cyvra.experiment.ui.lock.PinSetupScreen(
                navController = navController,
                onPinSetSuccess = { 
                    com.cyvra.experiment.data.local.LockPreferences(
                        navController.context
                    ).savePin(it)
                }
            )
        }
        composable("permissions") {
            PermissionsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable("web_blocker") {
            val viewModel: WebBlockerViewModel = hiltViewModel()
            WebBlockerScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToProtectApps: () -> Unit,
    onNavigateToPermissions: () -> Unit,
    onNavigateToWebBlocker: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isAccessibilityEnabled by remember { mutableStateOf(false) }
    var hasOverlayPermission by remember { mutableStateOf(false) }
    var hasCameraPermission by remember { mutableStateOf(false) }

    // File picker for APK files
    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val scanIntent = Intent(context, com.cyvra.experiment.ui.scan.ScanActivity::class.java).apply {
                data = uri
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(scanIntent)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAccessibilityEnabled = PermissionHelper.isAccessibilityServiceEnabled(context)
                hasOverlayPermission = PermissionHelper.hasOverlayPermission(context)
                hasCameraPermission = PermissionHelper.hasCameraPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val allPermissionsGranted = isAccessibilityEnabled && hasOverlayPermission && hasCameraPermission

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Cyvra Experiment",
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF6C63FF),
                                Color(0xFF3F3D9E)
                            )
                        )
                    )
                    .padding(24.dp)
            ) {
                Column {
                    Text(
                        "Cybersecurity Experiment",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Ada ide langsung gaskeun boskuh",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            PermissionStatusBanner(
                isAccessibilityEnabled = isAccessibilityEnabled,
                hasOverlayPermission = hasOverlayPermission,
                hasCameraPermission = hasCameraPermission,
                allGranted = allPermissionsGranted,
                onClick = onNavigateToPermissions
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                "Security Features",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            FeatureCard(
                icon = Icons.Default.Shield,
                title = "Protect Apps",
                subtitle = if (allPermissionsGranted) "Fake crash shield for your private apps" else "Setup required to enable",
                gradientColors = if (allPermissionsGranted) 
                    listOf(Color(0xFF6C63FF), Color(0xFF3F3D9E))
                else 
                    listOf(Color.Gray, Color.DarkGray),
                onClick = { 
                    if (allPermissionsGranted) onNavigateToProtectApps() 
                    else onNavigateToPermissions() 
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            FeatureCard(
                icon = Icons.Default.Security,
                title = "Install Scanner",
                subtitle = "Scan & install APK files with security check",
                gradientColors = listOf(Color(0xFF00B894), Color(0xFF00CEC9)),
                onClick = {
                    apkPickerLauncher.launch("application/vnd.android.package-archive")
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            FeatureCard(
                icon = Icons.Default.Block,
                title = "Website Blocker",
                subtitle = "Block access to any website via local VPN",
                gradientColors = listOf(Color(0xFFe17055), Color(0xFFd63031)),
                onClick = { onNavigateToWebBlocker() }
            )
        }
    }
}

@Composable
fun PermissionStatusBanner(
    isAccessibilityEnabled: Boolean,
    hasOverlayPermission: Boolean,
    hasCameraPermission: Boolean,
    allGranted: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (allGranted)
            Color(0xFF00B894).copy(alpha = 0.1f)
        else
            Color(0xFFFF6B6B).copy(alpha = 0.1f),
        animationSpec = tween(300),
        label = "banner_bg"
    )

    val borderColor = if (allGranted) Color(0xFF00B894) else Color(0xFFFF6B6B)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(borderColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (allGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = borderColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (allGranted) "Protection Active" else "Setup Required",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium,
                    color = borderColor
                )

                if (!allGranted) {
                    val missing = mutableListOf<String>()
                    if (!isAccessibilityEnabled) missing.add("Accessibility")
                    if (!hasOverlayPermission) missing.add("Overlay")
                    if (!hasCameraPermission) missing.add("Camera")
                    Text(
                        "Missing: ${missing.joinToString(", ")} — Tap to fix",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "All permissions granted ✓",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF00B894)
                    )
                }
            }
        }
    }
}

@Composable
fun FeatureCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    gradientColors: List<Color>,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(gradientColors)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
