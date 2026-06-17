package com.cyvra.experiment.ui.protectapps

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyvra.experiment.data.local.GesturePreferences

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GestureSettingsScreen(
    viewModel: ProtectAppsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToPinSetup: () -> Unit
) {
    val gestureType by viewModel.gestureType.collectAsState()
    val volumeHoldDuration by viewModel.volumeHoldDuration.collectAsState()
    val tapCount by viewModel.tapCount.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Security Settings") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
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
                .verticalScroll(rememberScrollState())
        ) {
            // Info Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFFF6B6B),
                                Color(0xFFEE5A24)
                            )
                        )
                    )
                    .padding(20.dp)
            ) {
                Column {
                    Text(
                        "Secret Unlock Gesture",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Choose how you want to dismiss the fake crash and open the real app. Only you should know this gesture!",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                "Select Gesture Type",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Gesture Options
            GestureOptionCard(
                icon = Icons.Default.TouchApp,
                title = "Multi-Tap Screen",
                description = "Tap the crash screen multiple times quickly",
                isSelected = gestureType == GesturePreferences.GESTURE_TRIPLE_TAP,
                onClick = { viewModel.setGestureType(GesturePreferences.GESTURE_TRIPLE_TAP) }
            )

            GestureOptionCard(
                icon = Icons.Default.VolumeDown,
                title = "Hold Volume Down",
                description = "Press and hold the volume down button",
                isSelected = gestureType == GesturePreferences.GESTURE_VOLUME_DOWN_HOLD,
                onClick = { viewModel.setGestureType(GesturePreferences.GESTURE_VOLUME_DOWN_HOLD) }
            )

            GestureOptionCard(
                icon = Icons.Default.Replay,
                title = "Double-Tap Back",
                description = "Press the back button/gesture twice quickly",
                isSelected = gestureType == GesturePreferences.GESTURE_DOUBLE_TAP_BACK,
                onClick = { viewModel.setGestureType(GesturePreferences.GESTURE_DOUBLE_TAP_BACK) }
            )

            GestureOptionCard(
                icon = Icons.Default.Gesture,
                title = "Three-Finger Swipe Up",
                description = "Swipe up with three fingers simultaneously",
                isSelected = gestureType == GesturePreferences.GESTURE_SWIPE_UP_THREE_FINGERS,
                onClick = { viewModel.setGestureType(GesturePreferences.GESTURE_SWIPE_UP_THREE_FINGERS) }
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Dynamic settings based on gesture type
            when (gestureType) {
                GesturePreferences.GESTURE_TRIPLE_TAP -> {
                    Text(
                        "Tap Count",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "How many taps to unlock: $tapCount",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Slider(
                        value = tapCount.toFloat(),
                        onValueChange = { viewModel.setTapCount(it.toInt()) },
                        valueRange = 3f..7f,
                        steps = 3,
                        modifier = Modifier.padding(horizontal = 16.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF6C63FF),
                            activeTrackColor = Color(0xFF6C63FF)
                        )
                    )
                    Text(
                        "${tapCount}x taps required",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF6C63FF),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                GesturePreferences.GESTURE_VOLUME_DOWN_HOLD -> {
                    Text(
                        "Hold Duration",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Hold for: $volumeHoldDuration seconds",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Slider(
                        value = volumeHoldDuration.toFloat(),
                        onValueChange = { viewModel.setVolumeHoldDuration(it.toInt()) },
                        valueRange = 2f..10f,
                        steps = 7,
                        modifier = Modifier.padding(horizontal = 16.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF6C63FF),
                            activeTrackColor = Color(0xFF6C63FF)
                        )
                    )
                    Text(
                        "${volumeHoldDuration}s hold required",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF6C63FF),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))

            // PIN Settings
            Text(
                "App Lock PIN",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clickable { onNavigateToPinSetup() },
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                 Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                 ) {
                     Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF6B6B).copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                     ) {
                         Icon(
                            Icons.Default.Lock, 
                            contentDescription = null,
                            tint = Color(0xFFFF6B6B)
                         )
                     }
                     Spacer(modifier = Modifier.width(16.dp))
                     Column {
                        Text("Reset PIN Code", fontWeight = FontWeight.SemiBold)
                        Text("Change the 4-digit code for Locked apps", style = MaterialTheme.typography.bodySmall)
                     }
                 }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun GestureOptionCard(
    icon: ImageVector,
    title: String,
    description: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) Color(0xFF6C63FF) else Color.Transparent,
        animationSpec = tween(300),
        label = "border_color"
    )

    val bgColor by animateColorAsState(
        targetValue = if (isSelected)
            Color(0xFF6C63FF).copy(alpha = 0.08f)
        else
            Color.Transparent,
        animationSpec = tween(300),
        label = "bg_color"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .border(
                width = 2.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 2.dp else 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) Color(0xFF6C63FF).copy(alpha = 0.15f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (isSelected) Color(0xFF6C63FF)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSelected) Color(0xFF6C63FF)
                    else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isSelected) {
                RadioButton(
                    selected = true,
                    onClick = null,
                    colors = RadioButtonDefaults.colors(
                        selectedColor = Color(0xFF6C63FF)
                    )
                )
            }
        }
    }
}
