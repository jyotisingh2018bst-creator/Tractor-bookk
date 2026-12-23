package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.HarvestYellow
import com.example.viewmodel.TractorViewModel

@Composable
fun AppLockScreen(viewModel: TractorViewModel, onUnlocked: () -> Unit) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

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
                Text("Enter your 4-digit App PIN to unlock", fontSize = 13.sp, color = Color.Gray)

                OutlinedTextField(
                    value = enteredPin,
                    onValueChange = { enteredPin = it; errorMessage = null },
                    label = { Text("App PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMessage != null) {
                    Text(errorMessage!!, color = Color.Red, fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        if (enteredPin == viewModel.appLockPin) {
                            viewModel.unlockApp()
                            onUnlocked()
                        } else {
                            errorMessage = "Wrong PIN! Default is 1234"
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Unlock App", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
