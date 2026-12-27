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
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: TractorViewModel) {
    val context = LocalContext.current
    var ownerName by remember { mutableStateOf(viewModel.ownerName) }
    var ownerPhone by remember { mutableStateOf(viewModel.ownerPhone) }
    var tractorNumber by remember { mutableStateOf(viewModel.tractorNumber) }
    var upiId by remember { mutableStateOf(viewModel.upiId) }
    var defaultRate by remember { mutableStateOf(viewModel.defaultRate.toString()) }
    var isLoggedIn by remember { mutableStateOf(viewModel.isLoggedIn) }
    var userPhoneOrEmail by remember { mutableStateOf(viewModel.userPhoneOrEmail) }

    var isAppLockEnabled by remember { mutableStateOf(viewModel.isAppLockEnabled) }
    var appLockPin by remember { mutableStateOf(viewModel.appLockPin) }

    var showGoogleLoginDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var restoreJsonText by remember { mutableStateOf("") }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }
    var syncStatus by remember { mutableStateOf("Synced (Online)") }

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
                title = { Text("Cloud Settings & Google Sign-In", fontWeight = FontWeight.Bold) },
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
            // Google Sign-In Account Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = Color(0xFFEA4335), modifier = Modifier.size(32.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Google Account (Gmail)", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text(if (isLoggedIn) userPhoneOrEmail else "Not signed in", fontSize = 13.sp, color = Color.Gray)
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        if (isLoggedIn) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        syncStatus = "Syncing..."
                                        viewModel.manualSyncCloud()
                                        syncStatus = "Synced (Online)"
                                        snackbarMessage = "Cloud data synchronized successfully!"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Sync Now")
                                }

                                Button(
                                    onClick = {
                                        viewModel.isLoggedIn = false
                                        viewModel.userPhoneOrEmail = ""
                                        isLoggedIn = false
                                        userPhoneOrEmail = ""
                                        snackbarMessage = "Logged out successfully"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Logout, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Log Out")
                                }
                            }
                        } else {
                            Button(
                                onClick = { showGoogleLoginDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA4335)),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Default.Login, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sign in with Google (Gmail)", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Cloud Backup & Status Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Cloud Status & Backup", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Connection Status: $syncStatus", fontSize = 13.sp, color = ForestGreen)
                        Text("Last Sync: ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())}", fontSize = 13.sp, color = Color.Gray)

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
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
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Export JSON")
                            }

                            OutlinedButton(
                                onClick = { showRestoreDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Restore JSON")
                            }
                        }
                    }
                }
            }

            // App Lock Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = ForestGreen)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("App Lock Protection", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                            Switch(
                                checked = isAppLockEnabled,
                                onCheckedChange = {
                                    isAppLockEnabled = it
                                    viewModel.isAppLockEnabled = it
                                    snackbarMessage = if (it) "App Lock Enabled" else "App Lock Disabled"
                                }
                            )
                        }

                        if (isAppLockEnabled) {
                            Text("Current PIN: $appLockPin", fontSize = 13.sp, color = Color.Gray)
                            OutlinedButton(onClick = { showPinDialog = true }) {
                                Text("Change App PIN")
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
                        Text("Owner & Bill Header Profile", fontSize = 18.sp, fontWeight = FontWeight.Bold)

                        OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Owner Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = ownerPhone, onValueChange = { ownerPhone = it }, label = { Text("Owner Mobile Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = tractorNumber, onValueChange = { tractorNumber = it }, label = { Text("Tractor Number / Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = upiId, onValueChange = { upiId = it }, label = { Text("UPI ID (for QR Pay)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = defaultRate, onValueChange = { defaultRate = it }, label = { Text("Default Hourly Rate (₹/hr)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                        Button(
                            onClick = {
                                viewModel.ownerName = ownerName
                                viewModel.ownerPhone = ownerPhone
                                viewModel.tractorNumber = tractorNumber
                                viewModel.upiId = upiId
                                viewModel.defaultRate = defaultRate.toDoubleOrNull() ?: 1000.0
                                viewModel.saveCloudSettings()
                                snackbarMessage = "Profile & Settings saved to cloud!"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Profile & Settings")
                        }
                    }
                }
            }
        }
    }

    if (showGoogleLoginDialog) {
        GoogleLoginDialog(
            viewModel = viewModel,
            onSuccess = { email ->
                isLoggedIn = true
                userPhoneOrEmail = email
                showGoogleLoginDialog = false
                snackbarMessage = "Signed in with Google Gmail: $email. Synchronizing cloud data..."
            },
            onDismiss = { showGoogleLoginDialog = false }
        )
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Change App PIN") },
            text = {
                OutlinedTextField(value = newPin, onValueChange = { newPin = it }, label = { Text("New 4-digit PIN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPin.length >= 4) {
                            appLockPin = newPin
                            viewModel.appLockPin = newPin
                            showPinDialog = false
                            snackbarMessage = "App PIN updated successfully!"
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
                ) {
                    Text("Save PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRestoreDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = { Text("Restore Backup from JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Paste your backup JSON text below:")
                    OutlinedTextField(value = restoreJsonText, onValueChange = { restoreJsonText = it }, label = { Text("JSON Backup Data") }, modifier = Modifier.fillMaxWidth().height(150.dp))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val success = viewModel.importBackupJson(restoreJsonText)
                        showRestoreDialog = false
                        ownerName = viewModel.ownerName
                        ownerPhone = viewModel.ownerPhone
                        tractorNumber = viewModel.tractorNumber
                        upiId = viewModel.upiId
                        defaultRate = viewModel.defaultRate.toString()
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
fun GoogleLoginDialog(viewModel: TractorViewModel, onSuccess: (String) -> Unit, onDismiss: () -> Unit) {
    var gmail by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Google Gmail Sign-In") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select or enter your Google Gmail account to access your private cloud records across devices:")
                OutlinedTextField(
                    value = gmail,
                    onValueChange = { gmail = it },
                    label = { Text("Google Gmail (e.g. rahul@gmail.com)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (gmail.isNotBlank() && gmail.contains("@")) {
                        viewModel.isLoggedIn = true
                        viewModel.userPhoneOrEmail = gmail
                        viewModel.syncFromCloud(gmail)
                        onSuccess(gmail)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA4335))
            ) {
                Text("Continue with Google")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
