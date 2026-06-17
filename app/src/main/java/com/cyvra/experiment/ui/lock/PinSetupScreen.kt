package com.cyvra.experiment.ui.lock

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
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
import androidx.navigation.NavController
import com.cyvra.experiment.data.local.LockPreferences

enum class SetupState {
    VERIFY_OLD,
    SET_NEW,
    CONFIRM_NEW
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinSetupScreen(
    navController: NavController,
    onPinSetSuccess: (String) -> Unit
) {
    val context = LocalContext.current
    val lockPrefs = remember { LockPreferences(context) }
    
    var currentState by remember { 
        mutableStateOf(if (lockPrefs.isPinSet()) SetupState.VERIFY_OLD else SetupState.SET_NEW) 
    }
    
    var oldPinInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    
    val correctOldPin = remember { lockPrefs.getPin() ?: "" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        when(currentState) {
                            SetupState.VERIFY_OLD -> "Verify Old PIN"
                            SetupState.SET_NEW -> "Set New PIN"
                            SetupState.CONFIRM_NEW -> "Confirm PIN"
                        }
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Text(
                when(currentState) {
                    SetupState.VERIFY_OLD -> "Enter your current 4-digit PIN"
                    SetupState.SET_NEW -> "Enter a new 4-digit PIN"
                    SetupState.CONFIRM_NEW -> "Re-enter your new PIN"
                },
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            // PIN Dots
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val displayPin = when(currentState) {
                    SetupState.VERIFY_OLD -> oldPinInput
                    SetupState.SET_NEW -> newPinInput
                    SetupState.CONFIRM_NEW -> confirmPinInput
                }
                repeat(4) { index ->
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(
                                if (index < displayPin.length) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(48.dp))

            // Numpad
            Numpad(
                onDigitClick = { digit ->
                    when (currentState) {
                        SetupState.VERIFY_OLD -> {
                            if (oldPinInput.length < 4) {
                                oldPinInput += digit
                                if (oldPinInput.length == 4) {
                                    if (oldPinInput == correctOldPin) {
                                        currentState = SetupState.SET_NEW
                                    } else {
                                        oldPinInput = ""
                                        Toast.makeText(context, "Wrong PIN. Try again.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                        SetupState.SET_NEW -> {
                            if (newPinInput.length < 4) {
                                newPinInput += digit
                                if (newPinInput.length == 4) {
                                    currentState = SetupState.CONFIRM_NEW
                                }
                            }
                        }
                        SetupState.CONFIRM_NEW -> {
                            if (confirmPinInput.length < 4) {
                                confirmPinInput += digit
                                if (confirmPinInput.length == 4) {
                                    if (confirmPinInput == newPinInput) {
                                        onPinSetSuccess(confirmPinInput)
                                        Toast.makeText(context, "PIN Updated Successfully!", Toast.LENGTH_SHORT).show()
                                        navController.popBackStack()
                                    } else {
                                        confirmPinInput = ""
                                        Toast.makeText(context, "PINs do not match. Try again.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    }
                },
                onDeleteClick = {
                    when (currentState) {
                        SetupState.VERIFY_OLD -> if (oldPinInput.isNotEmpty()) oldPinInput = oldPinInput.dropLast(1)
                        SetupState.SET_NEW -> if (newPinInput.isNotEmpty()) newPinInput = newPinInput.dropLast(1)
                        SetupState.CONFIRM_NEW -> {
                            if (confirmPinInput.isNotEmpty()) confirmPinInput = confirmPinInput.dropLast(1)
                            else currentState = SetupState.SET_NEW
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun Numpad(
    onDigitClick: (String) -> Unit,
    onDeleteClick: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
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
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(
                                if (key.isEmpty()) Color.Transparent
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable(enabled = key.isNotEmpty()) {
                                if (key == "DEL") onDeleteClick()
                                else onDigitClick(key)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (key == "DEL") {
                            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Delete")
                        } else if (key.isNotEmpty()) {
                            Text(
                                text = key,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
