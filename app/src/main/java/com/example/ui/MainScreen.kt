package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.ui.screens.*
import com.example.viewmodel.TractorViewModel

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    object Home : Screen("home", "Home", Icons.Default.Home)
    object Hisab : Screen("hisab", "Hisab", Icons.Default.ReceiptLong)
    object Kisan : Screen("kisan", "Kisan", Icons.Default.People)
    object QrPay : Screen("qr_pay", "QR Pay", Icons.Default.QrCode2)
    object Settings : Screen("settings", "Settings", Icons.Default.Settings)
}

@Composable
fun MainScreen(viewModel: TractorViewModel) {
    val context = LocalContext.current
    val isAppLockEnabled = viewModel.isAppLockEnabled
    val isUnlocked by viewModel.isUnlocked.collectAsState()
    val updateInfo by viewModel.updateInfo.collectAsState()
    var showUpdateDialog by remember { mutableStateOf(true) }

    if (updateInfo != null && showUpdateDialog) {
        val (tagName, releaseUrl) = updateInfo!!
        AlertDialog(
            onDismissRequest = { showUpdateDialog = false },
            title = { Text("Naya Update Uplabdh Hai!") },
            text = { Text("Tractor Book ka naya version ($tagName) GitHub Releases par uplabdh hai. Naye features aur bug fixes ke liye abhi update karein.") },
            confirmButton = {
                Button(
                    onClick = {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl))
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                        showUpdateDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Update Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUpdateDialog = false }) {
                    Text("Baad Mein")
                }
            }
        )
    }

    if (isAppLockEnabled && !isUnlocked) {
        AppLockScreen(viewModel = viewModel, onUnlocked = {})
    } else {
        val items = listOf(
            Screen.Home,
            Screen.Hisab,
            Screen.Kisan,
            Screen.QrPay,
            Screen.Settings
        )

        var currentRoute by remember { mutableStateOf("home") }

        Scaffold(
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    items.forEach { screen ->
                        NavigationBarItem(
                            icon = { Icon(screen.icon, contentDescription = screen.title) },
                            label = { Text(screen.title) },
                            selected = currentRoute == screen.route,
                            onClick = { currentRoute = screen.route },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                color = MaterialTheme.colorScheme.background
            ) {
                when (currentRoute) {
                    Screen.Home.route -> HomeScreen(viewModel)
                    Screen.Hisab.route -> HisabScreen(viewModel)
                    Screen.Kisan.route -> KisanScreen(viewModel)
                    Screen.QrPay.route -> QrPayScreen(viewModel)
                    Screen.Settings.route -> SettingsScreen(viewModel)
                }
            }
        }
    }
}
