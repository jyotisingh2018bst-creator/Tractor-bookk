package com.example.ui.screens

import android.content.Intent
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.HarvestYellow
import com.example.viewmodel.TractorViewModel
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: TractorViewModel) {
    val context = LocalContext.current
    var ownerName by remember { mutableStateOf(viewModel.ownerName) }
    var tractorNumber by remember { mutableStateOf(viewModel.tractorNumber) }
    var upiId by remember { mutableStateOf(viewModel.upiId) }
    var defaultRate by remember { mutableStateOf(viewModel.defaultRate.toString()) }
    var isLoggedIn by remember { mutableStateOf(viewModel.isLoggedIn) }
    var userPhoneOrEmail by remember { mutableStateOf(viewModel.userPhoneOrEmail) }

    var showLoginDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var restoreJsonText by remember { mutableStateOf("") }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            snackbarMessage = null
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Settings & Backup", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { paddingVals ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingVals),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Login / Cloud Sync Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, tint = ForestGreen)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Cloud Sync & Account", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        if (isLoggedIn) {
                            Text("Logged in as: $userPhoneOrEmail", fontWeight = FontWeight.Medium, color = ForestGreen)
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    viewModel.isLoggedIn = false
                                    viewModel.userPhoneOrEmail = ""
                                    isLoggedIn = false
                                    userPhoneOrEmail = ""
                                    snackbarMessage = "Logged out successfully"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                            ) {
                                Text("Log Out")
                            }
                        } else {
                            Text("Sign in to back up your hisab-kitab securely to cloud Firestore.", fontSize = 13.sp, color = Color.Gray)
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { showLoginDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
                            ) {
                                Icon(Icons.Default.Login, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sign In / Register")
                            }
                        }
                    }
                }
            }

            // Tractor & Owner Profile Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Tractor & Owner Details", fontSize = 18.sp, fontWeight = FontWeight.Bold)

                        OutlinedTextField(
                            value = ownerName,
                            onValueChange = { ownerName = it },
                            label = { Text("Owner Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = tractorNumber,
                            onValueChange = { tractorNumber = it },
                            label = { Text("Tractor Number / Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = upiId,
                            onValueChange = { upiId = it },
                            label = { Text("UPI ID (for QR Pay)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = defaultRate,
                            onValueChange = { defaultRate = it },
                            label = { Text("Default Hourly Rate (₹/hr)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                viewModel.ownerName = ownerName
                                viewModel.tractorNumber = tractorNumber
                                viewModel.upiId = upiId
                                viewModel.defaultRate = defaultRate.toDoubleOrNull() ?: 600.0
                                snackbarMessage = "Settings saved successfully!"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Settings")
                        }
                    }
                }
            }

            // Backup & Restore Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Offline Backup & Restore", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Export all entries and settings to a JSON file or restore from a backup file.", fontSize = 13.sp, color = Color.Gray)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {
                                    val jsonStr = viewModel.exportBackupJson()
                                    val file = File(context.cacheDir, "tractor_book_backup.json")
                                    try {
                                        FileOutputStream(file).use { it.write(jsonStr.toByteArray()) }
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/json"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Download Backup JSON"))
                                    } catch (e: Exception) {
                                        snackbarMessage = "Backup failed: ${e.message}"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = HarvestYellow, contentColor = Color.Black),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Backup")
                            }

                            Button(
                                onClick = { showRestoreDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF64748B)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Upload, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Restore")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLoginDialog) {
        LoginDialog(
            viewModel = viewModel,
            onSuccess = { phoneOrEmail ->
                isLoggedIn = true
                userPhoneOrEmail = phoneOrEmail
                showLoginDialog = false
                snackbarMessage = "Successfully logged in as $phoneOrEmail"
            },
            onDismiss = { showLoginDialog = false }
        )
    }

    if (showRestoreDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = { Text("Restore Backup from JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Paste your backup JSON text below:")
                    OutlinedTextField(
                        value = restoreJsonText,
                        onValueChange = { restoreJsonText = it },
                        label = { Text("JSON Backup Data") },
                        modifier = Modifier.fillMaxWidth().height(150.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val success = viewModel.importBackupJson(restoreJsonText)
                        showRestoreDialog = false
                        snackbarMessage = if (success) "Backup restored successfully!" else "Restore failed: Invalid JSON"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun LoginDialog(viewModel: TractorViewModel, onSuccess: (String) -> Unit, onDismiss: () -> Unit) {
    var phoneOrEmail by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var isPhoneMode by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sign In / Register") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isPhoneMode, onClick = { isPhoneMode = true }, label = { Text("Phone + PIN") })
                    FilterChip(selected = !isPhoneMode, onClick = { isPhoneMode = false }, label = { Text("Email / Gmail") })
                }

                OutlinedTextField(
                    value = phoneOrEmail,
                    onValueChange = { phoneOrEmail = it },
                    label = { Text(if (isPhoneMode) "10-Digit Mobile Number" else "Email Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text(if (isPhoneMode) "4-Digit PIN" else "Password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (phoneOrEmail.isNotBlank()) {
                        viewModel.isLoggedIn = true
                        viewModel.userPhoneOrEmail = phoneOrEmail
                        onSuccess(phoneOrEmail)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
            ) {
                Text("Login")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
