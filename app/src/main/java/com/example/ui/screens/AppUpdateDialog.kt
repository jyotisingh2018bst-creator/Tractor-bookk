package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.AppUpdateClient
import com.example.ui.L
import com.example.viewmodel.AppUpdateViewModel
import com.example.viewmodel.UpdateState

val LocalAppUpdates=compositionLocalOf<AppUpdateViewModel?> { null }

@Composable
fun AppUpdateDialog(updater: AppUpdateViewModel) {
    val state by updater.state.collectAsState()
    val context=LocalContext.current
    var installError by remember { mutableStateOf("") }
    LaunchedEffect(state) { if(state !is UpdateState.Ready) installError="" }
    when(val s=state) {
        UpdateState.Idle -> Unit
        is UpdateState.Checking -> if(s.manual) AlertDialog(
            onDismissRequest=updater::later,title={Text(L("Checking for updates"))},
            text={LinearProgressIndicator(Modifier.fillMaxWidth())},
            confirmButton={TextButton(onClick=updater::later){Text(L("Later"))}}
        )
        is UpdateState.Available -> AlertDialog(
            onDismissRequest=updater::later,
            icon={Icon(Icons.Default.SystemUpdate,null,tint=MaterialTheme.colorScheme.primary)},
            title={Text(L("New update available"),fontWeight=FontWeight.Bold)},
            text={
                Column(Modifier.heightIn(max=300.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text("Tractor Book ${s.info.versionName}",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                    Text("${L("Installed version")}: ${updater.installedName}")
                    if(s.info.notes.isNotBlank()) Text(s.info.notes)
                    Text("${String.format(java.util.Locale.US,"%.1f",s.info.sizeBytes/(1024.0*1024))} MB",
                        style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(L("Your existing records and Google account stay on this phone."),style=MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton={Button(onClick={updater.download(s.info)}) {Text(L("Update now"))}},
            dismissButton={TextButton(onClick=updater::later){Text(L("Later"))}}
        )
        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest={},
            title={Text(L("Downloading update"))},
            text={
                Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                    LinearProgressIndicator(progress={s.percent/100f},modifier=Modifier.fillMaxWidth())
                    Text("${s.percent}%")
                    Text(L("The APK will be verified before installation."),style=MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton={TextButton(onClick=updater::closeOrCancel){Text(L("Cancel"))}}
        )
        is UpdateState.Ready -> AlertDialog(
            onDismissRequest=updater::later,
            icon={Icon(Icons.Default.VerifiedUser,null,tint=MaterialTheme.colorScheme.primary)},
            title={Text(L("Ready to install"))},
            text={
                Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Text("Tractor Book ${s.info.versionName}",fontWeight=FontWeight.Bold)
                    Text(L("The APK will be verified before installation."),style=MaterialTheme.typography.bodySmall)
                    Text(L("Android may ask you to allow app installs. Return here and tap Install update again."))
                    if(installError.isNotBlank()) Text(installError,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton={Button(onClick={
                try {
                    AppUpdateClient().validateApk(context,s.file,s.info)
                    if(Build.VERSION.SDK_INT>=26 && !context.packageManager.canRequestPackageInstalls()) {
                        val settings=Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:${context.packageName}"))
                        context.startActivity(settings)
                        installError=LATER_INSTALL_HINT
                    } else {
                        val uri=FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",s.file)
                        val install=Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(install)
                        installError=""
                    }
                } catch(e:Exception) { installError=e.localizedMessage ?: "Cannot open Android installer." }
            }){Text(L("Install update"))}},
            dismissButton={TextButton(onClick=updater::later){Text(L("Later"))}}
        )
        UpdateState.Current -> AlertDialog(onDismissRequest=updater::later,
            title={Text(L("You are up to date"))},text={Text("Tractor Book ${updater.installedName}")},
            confirmButton={TextButton(onClick=updater::later){Text(L("Close"))}})
        is UpdateState.Error -> AlertDialog(onDismissRequest=updater::later,
            title={Text(L("Update failed"))},text={Text(s.message)},
            confirmButton={Button(onClick={ if(s.retry!=null) updater.download(s.retry) else updater.check(true) }){Text(L("Retry"))}},
            dismissButton={TextButton(onClick=updater::later){Text(L("Later"))}})
    }
}
private const val LATER_INSTALL_HINT="Allow installs in Android settings, then return and tap Install update."
