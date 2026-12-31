package com.example.ui.screens

import com.example.ui.L
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.viewmodel.TractorViewModel
import com.example.data.WorkRates
import com.example.data.HisabInput
import kotlinx.coroutines.launch

private fun Context.activity(): Activity? = when(this) { is Activity -> this; is ContextWrapper -> baseContext.activity(); else -> null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: TractorViewModel) {
    val updates=LocalAppUpdates.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by viewModel.user.collectAsState()
    val status by viewModel.syncStatus.collectAsState()
    val lastSync by viewModel.lastSync.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()
    val legacyCount by viewModel.legacyCount.collectAsState()
    val settingsVersion by viewModel.settingsVersion.collectAsState()
    var ownerName by remember { mutableStateOf(viewModel.ownerName) }
    var ownerPhone by remember { mutableStateOf(viewModel.ownerPhone) }
    var tractorNumber by remember { mutableStateOf(viewModel.tractorNumber) }
    var upiId by remember { mutableStateOf(viewModel.upiId) }
    var defaultRate by remember { mutableStateOf(viewModel.defaultRate.toString()) }
    var editing by remember { mutableStateOf(false) }
    var ratesEditing by remember { mutableStateOf(false) }
    var workRateInputs by remember {
        mutableStateOf(viewModel.workRateDefaults().mapValues { WorkRates.format(it.value) })
    }
    LaunchedEffect(settingsVersion) {
        if (!ratesEditing) workRateInputs = viewModel.workRateDefaults().mapValues { WorkRates.format(it.value) }
    }
    LaunchedEffect(settingsVersion) { if (!editing) {
        ownerName = viewModel.ownerName; ownerPhone = viewModel.ownerPhone; tractorNumber = viewModel.tractorNumber
        upiId = viewModel.upiId; defaultRate = viewModel.defaultRate.toString()
    } }
    var bighaRateText by remember { mutableStateOf(viewModel.bighaRate?.let(WorkRates::format).orEmpty()) }
    var bighaRateEditing by remember { mutableStateOf(false) }
    val bighaEnabled=remember(settingsVersion){viewModel.bighaMode}
    LaunchedEffect(settingsVersion) { if(!bighaRateEditing) bighaRateText=viewModel.bighaRate?.let(WorkRates::format).orEmpty() }
    var lockEnabled by remember { mutableStateOf(viewModel.isAppLockEnabled) }
    var showPin by remember { mutableStateOf(false) }
    var showMigrate by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { if (message.isNotBlank()) { snackbar.showSnackbar(message); viewModel.clearMessage() } }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) try {
            context.contentResolver.openOutputStream(uri)?.use { it.write(viewModel.exportBackupJson().toByteArray()) } ?: error("Cannot write backup")
            viewModel.reportMessage("Backup saved on your phone.")
        } catch (e:Exception) { viewModel.reportMessage(e.localizedMessage ?: "Backup failed") }
    }
    val exportOld = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                val raw = viewModel.exportLegacyBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { it.write(raw.toByteArray()) } ?: error("Cannot write backup")
                viewModel.reportMessage("Original offline backup exported.")
            } catch(e:Exception) { viewModel.reportMessage(e.localizedMessage ?: "Export failed") }
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            importText = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Cannot read backup")
        } catch(e:Exception) { viewModel.reportMessage(e.localizedMessage ?: "Read failed") }
    }

    Scaffold(topBar = { TopAppBar(title = { Text(L("Settings"), fontWeight = FontWeight.Bold) }) }, snackbarHost = { SnackbarHost(snackbar) }) { p ->
        LazyColumn(Modifier.fillMaxSize().padding(p), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { AppLanguageSelector(viewModel) }
            if(updates!=null) item {
                Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(L("App updates"),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                        Text("${L("Installed version")}: ${updates.installedName}",style=MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick={updates.check(true)},modifier=Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.SystemUpdate,null); Spacer(Modifier.width(8.dp)); Text(L("Check for updates"))
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AccountCircle, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) {
                                Text(user?.displayName ?: "Google Account", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(user?.email.orEmpty(), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text(L(status), fontWeight = FontWeight.Bold, color = if (status == "Synced") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                        Text("Last confirmed sync: ${lastSync.ifBlank { "Not yet confirmed" }}", style = MaterialTheme.typography.bodySmall)
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = viewModel::manualSyncCloud, enabled = !busy, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Sync,null); Spacer(Modifier.width(5.dp)); Text(L("Sync now")) }
                            OutlinedButton(onClick = { context.activity()?.let(viewModel::logout) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(L("Log out")) }
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(L("Backup & restore"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("JSON backup फोन पर रखें। Restore केवल नए records मिलाता है; मौजूदा cloud data नहीं मिटाता।")
                        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { export.launch("tractor-book-backup.json") }, modifier = Modifier.weight(1f)) { Text(L("Export JSON")) }
                            OutlinedButton(onClick = { import.launch(arrayOf("application/json","text/plain","application/octet-stream")) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(L("Import JSON")) }
                        }
                        if (legacyCount > 0) {
                            HorizontalDivider()
                            Text("$legacyCount पुराने offline records इस फोन पर हैं। सही Gmail की पुष्टि कर लें।", fontWeight = FontWeight.SemiBold)
                            OutlinedButton(onClick = { exportOld.launch("tractor-book-legacy-backup.json") }, modifier = Modifier.fillMaxWidth()) { Text(L("Export old backup")) }
                            Button(onClick = { showMigrate = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Merge old records to this account") }
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(L("Owner & bill details"), style = MaterialTheme.typography.titleMedium,fontWeight = FontWeight.Bold)
                        OutlinedTextField(ownerName,{ownerName=it;editing=true},label={Text(L("Owner name"))},singleLine=true,modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(ownerPhone,{ownerPhone=it;editing=true},label={Text(L("Mobile number"))},singleLine=true,modifier=Modifier.fillMaxWidth(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone))
                        OutlinedTextField(tractorNumber,{tractorNumber=it;editing=true},label={Text(L("Tractor number"))},singleLine=true,modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(upiId,{upiId=it;editing=true},label={Text("UPI ID")},singleLine=true,modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(defaultRate,{defaultRate=it;editing=true},label={Text(L("Custom hourly rate (₹)"))},singleLine=true,modifier=Modifier.fillMaxWidth(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                        Button(onClick = {
                            val rate=defaultRate.toDoubleOrNull()
                            if(rate == null || !rate.isFinite() || rate<0) viewModel.reportMessage("Enter a valid rate")
                            else {
                                viewModel.ownerName=ownerName;viewModel.ownerPhone=ownerPhone;viewModel.tractorNumber=tractorNumber;viewModel.upiId=upiId;viewModel.defaultRate=rate
                                editing=false;viewModel.saveCloudSettings()
                            }
                        },enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text(L("Save profile")) }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(L("Bigha billing"),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
                                Text(L(if(bighaEnabled) "Bigha mode ON" else "Hourly mode"),style=MaterialTheme.typography.bodySmall)
                            }
                            Switch(checked=bighaEnabled,onCheckedChange={viewModel.saveBighaSettings(it,viewModel.bighaRate)},enabled=!busy)
                        }
                        Text(L("For new non-trolley jobs, use bigha instead of hours. Old records keep their original units."),style=MaterialTheme.typography.bodySmall)
                        if(bighaEnabled) {
                            OutlinedTextField(bighaRateText,{bighaRateText=it;bighaRateEditing=true},label={Text(L("Default rate (₹/bigha)"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth())
                            Text(L("Optional. Enter your actual rate for each field; hourly rates are not converted."),style=MaterialTheme.typography.bodySmall)
                            Button(onClick={bighaRateEditing=false;viewModel.saveBighaSettings(true,HisabInput.amount(bighaRateText))},enabled=!busy && (bighaRateText.isBlank() || HisabInput.amount(bighaRateText)!=null),modifier=Modifier.fillMaxWidth()){Text(L("Save bigha rate"))}
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text(L("Work type rates"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                        Text("Hourly rates for all work, except Trolley which is charged per trolley. You can edit the rate for each job.",style=MaterialTheme.typography.bodySmall)
                        WorkRates.defaults.keys.forEach { type ->
                            val input = workRateInputs[type].orEmpty()
                            OutlinedTextField(
                                value=input, onValueChange={ text -> ratesEditing=true; workRateInputs=workRateInputs + (type to text) },
                                label={ Text("${L(type)} (₹/${WorkRates.unit(type)})") }, modifier=Modifier.fillMaxWidth(), singleLine=true,
                                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),
                                isError=input.toDoubleOrNull()?.let(WorkRates::isValid)!=true
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick={
                                ratesEditing=true; workRateInputs=WorkRates.defaults.mapValues { WorkRates.format(it.value) }
                            }, modifier=Modifier.weight(1f)) { Text(L("Reset rates")) }
                            Button(onClick={
                                val rates=workRateInputs.mapValues { it.value.toDouble() }
                                ratesEditing=false; viewModel.saveWorkRates(rates)
                            }, enabled=!busy && workRateInputs.values.all { it.toDoubleOrNull()?.let(WorkRates::isValid)==true },
                                modifier=Modifier.weight(1f)) { Text(L("Save rates")) }
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(L("App lock • PIN / fingerprint"),fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f)); Switch(lockEnabled,{ v -> if(v) showPin=true else { lockEnabled=false;viewModel.isAppLockEnabled=false } })
                        }
                        if(lockEnabled) { OutlinedButton(onClick={showPin=true}) { Text(L("Change PIN")) }; Text("Automatically locks when you leave the app. Uses the fingerprint already registered on this phone.",style=MaterialTheme.typography.bodySmall) }
                        Text("Firebase Project: ${viewModel.projectId}",style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
    if(showMigrate) AlertDialog(onDismissRequest={showMigrate=false},title={Text("Merge old records?")},text={Text("Old records will be uploaded to ${user?.email}. No original data will be deleted. Internet is required.")},confirmButton={Button(onClick={showMigrate=false;viewModel.migrateLegacy()}){Text("Merge")}},dismissButton={TextButton(onClick={showMigrate=false}){Text(L("Cancel"))}})
    if(importText!=null) AlertDialog(onDismissRequest={importText=null},title={Text("Import backup?")},text={Text("Merge backup into ${user?.email}? Existing record IDs will remain unchanged.")},confirmButton={Button(onClick={val raw=importText;importText=null;if(raw!=null)viewModel.importBackupJson(raw)}){Text(L("Import"))}},dismissButton={TextButton(onClick={importText=null}){Text(L("Cancel"))}})
    if(showPin) {
        var pin by remember { mutableStateOf("") }
        var confirmation by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest={showPin=false},title={Text("Set app PIN (4–6 digits)")},text={
            Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("PIN is saved on this phone. Registered fingerprint also unlocks the app.")
                OutlinedTextField(pin,{pin=it.filter { c->c in '0'..'9' }.take(6)},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),label={Text(L("New PIN"))},singleLine=true)
                OutlinedTextField(confirmation,{confirmation=it.filter { c->c in '0'..'9' }.take(6)},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),label={Text(L("Confirm PIN"))},singleLine=true)
                if(confirmation.isNotEmpty() && confirmation!=pin) Text("PINs do not match",color=MaterialTheme.colorScheme.error)
            }
        },confirmButton={Button(onClick={viewModel.setAppPin(pin);viewModel.unlockApp();viewModel.isAppLockEnabled=true;lockEnabled=true;showPin=false},enabled=pin.length in 4..6 && pin==confirmation){Text(L("Save"))}},dismissButton={TextButton(onClick={showPin=false}){Text(L("Cancel"))}})
    }
}
