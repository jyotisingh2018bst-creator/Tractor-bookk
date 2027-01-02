package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
    val settingsVersion by viewModel.settingsVersion.collectAsState()
    val isAppLockEnabled = remember(settingsVersion) { viewModel.isAppLockEnabled }
    val isUnlocked by viewModel.isUnlocked.collectAsState()

    val unlockedState = rememberSaveableStateHolder()
    val photoPicker=rememberFieldPhotoPicker()
    val language by viewModel.appLanguage.collectAsState()
    val voice=rememberVoiceEntry(language)
    CompositionLocalProvider(LocalFieldPhotoPicker provides photoPicker,LocalVoiceEntry provides voice) {
    if (isAppLockEnabled && !isUnlocked) {
        AppLockScreen(viewModel = viewModel, onUnlocked = {})
    } else unlockedState.SaveableStateProvider("unlocked") {
        val items = listOf(
            Screen.Home,
            Screen.Hisab,
            Screen.Kisan,
            Screen.QrPay,
            Screen.Settings
        )

        var currentRoute by rememberSaveable { mutableStateOf("home") }
        val reminderTarget by viewModel.reminderTarget.collectAsState()
        LaunchedEffect(reminderTarget){if(reminderTarget!=null)currentRoute="business"}

        val cloudStatus by viewModel.syncStatus.collectAsState()
        val cloudMessage by viewModel.message.collectAsState()
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(cloudMessage) {
            if (cloudMessage.isNotBlank() && currentRoute != "settings") {
                snackbar.showSnackbar(cloudMessage)
                viewModel.clearMessage()
            }
        }
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                if (cloudStatus != "Synced" && currentRoute != "settings") {
                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Cloud, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(L(cloudStatus), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { currentRoute = "settings" }) { Text("Details") }
                        }
                    }
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    items.forEach { screen ->
                        NavigationBarItem(
                            icon = { Icon(screen.icon, contentDescription = screen.title) },
                            label = { Text(L(screen.title)) },
                            selected = currentRoute == screen.route || (currentRoute=="business" && screen==Screen.Home),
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
                    Screen.Home.route -> HomeScreen(viewModel,onBusiness={currentRoute="business"})
                    "business" -> BusinessScreen(viewModel,onBack={currentRoute="home"},onHisab={currentRoute="hisab"})
                    Screen.Hisab.route -> HisabScreen(viewModel)
                    Screen.Kisan.route -> KisanScreen(viewModel)
                    Screen.QrPay.route -> QrPayScreen(viewModel)
                    Screen.Settings.route -> SettingsScreen(viewModel)
                }
            }
        }
    }
}
}
