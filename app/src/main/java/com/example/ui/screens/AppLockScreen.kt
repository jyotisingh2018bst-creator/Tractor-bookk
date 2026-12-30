package com.example.ui.screens

import com.example.ui.L
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.HarvestYellow
import com.example.viewmodel.TractorViewModel

@Composable
fun AppLockScreen(viewModel: TractorViewModel, onUnlocked: () -> Unit) {
    val context = LocalContext.current
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val biometricAvailable = BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    fun triggerBiometric() {
        if (!biometricAvailable) { errorMessage = "Register fingerprint in phone settings or use PIN."; return }
        var current = context
        while (current is android.content.ContextWrapper && current !is FragmentActivity) current = current.baseContext
        val activity = current as? FragmentActivity ?: return
        val executor = ContextCompat.getMainExecutor(context)
        val biometricPrompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                viewModel.unlockApp()
                onUnlocked()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                errorMessage = "Biometric error: $errString"
            }
            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                errorMessage = "Biometric authentication failed. Try again."
            }
        })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Tractor Book")
            .setSubtitle("Use your registered fingerprint")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("Use PIN")
            .build()

        try {
            biometricPrompt.authenticate(promptInfo)
        } catch (e: Exception) {
            errorMessage = "Biometric not available"
        }
    }

    LaunchedEffect(Unit) {
        val biometricManager = BiometricManager.from(context)
        if (biometricAvailable) {
            triggerBiometric()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.padding(24.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = ForestGreen, modifier = Modifier.size(48.dp))
                Text("Tractor Book Locked", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Unlock with fingerprint or your PIN", fontSize = 13.sp, color = Color.Gray)

                Button(
                    onClick = { triggerBiometric() },
                    enabled = biometricAvailable,
                    colors = ButtonDefaults.buttonColors(containerColor = HarvestYellow, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(L("Unlock with Fingerprint"), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }

                Divider()

                OutlinedTextField(
                    value = enteredPin,
                    onValueChange = { enteredPin = it.filter { c-> c in '0'..'9' }.take(6); errorMessage = null },
                    label = { Text("Enter 4–6 digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMessage != null) {
                    Text(errorMessage!!, color = Color.Red, fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        if (viewModel.checkPin(enteredPin)) {
                            viewModel.unlockApp()
                            onUnlocked()
                        } else {
                            errorMessage = "Incorrect PIN or temporarily locked. Try again in 30 seconds."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(L("Unlock with PIN"), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
