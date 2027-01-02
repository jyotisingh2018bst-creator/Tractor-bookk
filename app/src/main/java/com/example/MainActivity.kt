package com.example

import com.example.ui.L
import android.os.Bundle
import android.net.Uri
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.MainScreen
import com.example.ui.LocalAppLanguage
import com.example.ui.screens.AppLanguageSelector
import com.example.ui.screens.AppUpdateDialog
import com.example.ui.screens.LocalAppUpdates
import com.example.viewmodel.AppUpdateViewModel
import com.example.ui.theme.TractorBookTheme
import com.example.viewmodel.TractorViewModel
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val viewModel: TractorViewModel by viewModels()
    private val updater: AppUpdateViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        updater.check()
    }

    override fun onResume() {
        super.onResume()
        com.example.data.BusinessReminders.rearm(this)
    }
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if(intent.action==com.example.data.BusinessReminders.OPEN_ACTION) viewModel.openReminder(intent.data?.lastPathSegment)
    }
    override fun onStop() {
        super.onStop()
        viewModel.relockApp()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(savedInstanceState==null && intent.action==com.example.data.BusinessReminders.OPEN_ACTION) viewModel.openReminder(intent.data?.lastPathSegment)
        enableEdgeToEdge()
        setContent {
            TractorBookTheme {
                val language by viewModel.appLanguage.collectAsState()
                CompositionLocalProvider(LocalAppLanguage provides language, LocalAppUpdates provides updater) {
                val configured by viewModel.configured.collectAsState()
                val user by viewModel.user.collectAsState()
                val ready by viewModel.dataReady.collectAsState()
                val status by viewModel.syncStatus.collectAsState()
                val message by viewModel.message.collectAsState()
                val busy by viewModel.busy.collectAsState()
                val legacyCount by viewModel.legacyCount.collectAsState()
                val lockVersion by viewModel.settingsVersion.collectAsState()
                LaunchedEffect(lockVersion) {
                    if (viewModel.isAppLockEnabled) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                }
                val scope = rememberCoroutineScope()
                val configPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                    if (uri != null) try {
                        val raw = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: error("Cannot read selected file")
                        viewModel.configure(raw)
                    } catch (e: Exception) { viewModel.reportMessage(e.localizedMessage ?: "Configuration file not readable") }
                }
                val oldBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
                    if (uri != null) scope.launch {
                        try {
                            val json = viewModel.exportLegacyBackupJson()
                            contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } ?: error("Cannot open backup destination")
                            viewModel.reportMessage("Legacy backup exported. Old records are unchanged.")
                        } catch (e: Exception) { viewModel.reportMessage(e.localizedMessage ?: "Backup failed") }
                    }
                }
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (user != null && ready) {
                        key(user?.uid) { MainScreen(viewModel) }
                    } else {
                        Column(
                            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                Icon(Icons.Default.Agriculture, null, Modifier.padding(21.dp).size(56.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.height(22.dp))
                            Text("Tractor Book", fontSize = 31.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Cloud • आपका हिसाब, हर फोन पर", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(16.dp))
                            AppLanguageSelector(viewModel)
                            Spacer(Modifier.height(24.dp))
                            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (!configured) {
                                        Text("Cloud setup जरूरी है", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        Text("अपने Firebase project का google-services.json चुनें। केवल Google Sign-In चालू करने के बाद डाउनलोड किया गया नया config उपयोग करें।")
                                        Text("Android package: ${packageName}", style = MaterialTheme.typography.labelMedium)
                                        Button(onClick = { configPicker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                                            Text("Import Firebase config")
                                        }
                                        Text("आपके पुराने रिकॉर्ड नहीं मिटाए जाएंगे।", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else if (user == null) {
                                        Text(L("Google से लॉगिन करें"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        Text("उसी Gmail account से हर बार अपना सुरक्षित cloud हिसाब खोलें।")
                                        Button(onClick = { viewModel.signIn(this@MainActivity) }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                                            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White) else Text(L("G   Continue with Google"))
                                        }
                                    } else {
                                        Text("Cloud restore", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        Text(user?.email.orEmpty())
                                        Text(L(status))
                                        Text("पहली बार सही cloud डेटा मिलने तक कोई खाली हिसाब save नहीं होगा।")
                                        if (busy || status == "Connecting to cloud…") LinearProgressIndicator(Modifier.fillMaxWidth())
                                        OutlinedButton(onClick = viewModel::manualSyncCloud, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(L("Retry sync")) }
                                        TextButton(onClick = { viewModel.logout(this@MainActivity) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(L("Log out")) }
                                    }
                                    if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
                                }
                            }
                            if (legacyCount > 0) {
                                Spacer(Modifier.height(15.dp))
                                Text("इस फोन पर $legacyCount पुराने रिकॉर्ड मिले।")
                                OutlinedButton(onClick = { oldBackup.launch("tractor-book-legacy-backup.json") }, modifier = Modifier.fillMaxWidth()) { Text(L("Export old records safely")) }
                            }
                            Spacer(Modifier.height(14.dp))
                            Icon(Icons.Default.Cloud, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Google account • Private cloud ledger", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                AppUpdateDialog(updater)
                }
            }
        }
    }
}
