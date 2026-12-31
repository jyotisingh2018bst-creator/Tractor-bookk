package com.example.viewmodel

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.content.pm.PackageInfoCompat
import com.example.data.AppUpdateClient
import com.example.data.AppUpdateInfo
import com.example.data.CloudConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

sealed class UpdateState {
    object Idle: UpdateState()
    data class Checking(val manual:Boolean):UpdateState()
    data class Available(val info:AppUpdateInfo):UpdateState()
    data class Downloading(val info:AppUpdateInfo,val percent:Int):UpdateState()
    data class Ready(val info:AppUpdateInfo,val file:File):UpdateState()
    object Current:UpdateState()
    data class Error(val message:String,val retry:AppUpdateInfo?=null):UpdateState()
}

class AppUpdateViewModel(application: Application):AndroidViewModel(application) {
    private val app=application
    private val client=AppUpdateClient()
    private val _state=MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state=_state.asStateFlow()
    private var job:Job?=null
    private var lastCheck=Long.MIN_VALUE
    @Suppress("DEPRECATION")
    val installedCode:Long get()=PackageInfoCompat.getLongVersionCode(app.packageManager.getPackageInfo(app.packageName,0))
    @Suppress("DEPRECATION")
    val installedName:String get()=app.packageManager.getPackageInfo(app.packageName,0).versionName ?: installedCode.toString()
    fun check(manual:Boolean=false) {
        if(job?.isActive==true || _state.value is UpdateState.Downloading || _state.value is UpdateState.Ready || _state.value is UpdateState.Available) return
        val now=SystemClock.elapsedRealtime()
        if(!manual && lastCheck!=Long.MIN_VALUE && now-lastCheck<10*60_000L) return
        lastCheck=now
        _state.value=UpdateState.Checking(manual)
        job=viewModelScope.launch {
            try {
                val info=withContext(Dispatchers.IO) { client.latest(app.packageName) }
                _state.value=if(info!=null && info.isNewerThan(installedCode)) UpdateState.Available(info)
                    else if(manual) UpdateState.Current else UpdateState.Idle
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) {
                _state.value=if(manual) UpdateState.Error(e.localizedMessage ?: "Could not check for updates.") else UpdateState.Idle
            }
        }
    }
    fun download(info:AppUpdateInfo) {
        if(job?.isActive==true || !info.isNewerThan(installedCode)) return
        _state.value=UpdateState.Downloading(info,0)
        job=viewModelScope.launch {
            try {
                val file=withContext(Dispatchers.IO) {
                    kotlin.check(CloudConfig.prepareForUpdate(app)) { "Could not preserve cloud setup. Free some storage and retry." }
                    client.download(app,info) { percent -> _state.value=UpdateState.Downloading(info,percent) }
                }
                _state.value=UpdateState.Ready(info,file)
            } catch(e:CancellationException) { _state.value=UpdateState.Idle; throw e }
            catch(e:Exception) { _state.value=UpdateState.Error(e.localizedMessage ?: "Download failed.",info) }
        }
    }
    fun later() {
        if(_state.value is UpdateState.Downloading) return
        if(_state.value is UpdateState.Checking) job?.cancel()
        _state.value=UpdateState.Idle
    }
    fun closeOrCancel() {
        if(_state.value is UpdateState.Downloading) job?.cancel()
        _state.value=UpdateState.Idle
    }
}
