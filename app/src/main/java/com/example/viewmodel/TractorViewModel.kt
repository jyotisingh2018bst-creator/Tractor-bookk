package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FirestoreSyncManager
import com.example.data.TractorRepository
import com.example.data.WorkEntryEntity
import com.example.utils.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class TractorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = TractorRepository(application)
    private val firestoreSync = FirestoreSyncManager(application)

    val entries: StateFlow<List<WorkEntryEntity>> = repository.allEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var ownerName: String
        get() = repository.ownerName
        set(value) { repository.ownerName = value; _settingsVersion.value++ }

    var ownerPhone: String
        get() = repository.ownerPhone
        set(value) { repository.ownerPhone = value; _settingsVersion.value++ }

    var tractorNumber: String
        get() = repository.tractorNumber
        set(value) { repository.tractorNumber = value; _settingsVersion.value++ }

    var upiId: String
        get() = repository.upiId
        set(value) { repository.upiId = value; _settingsVersion.value++ }

    var defaultRate: Double
        get() = repository.defaultRate
        set(value) { repository.defaultRate = value; _settingsVersion.value++ }

    var isLoggedIn: Boolean
        get() = repository.isLoggedIn
        set(value) {
            repository.isLoggedIn = value
            _settingsVersion.value++
            if (value && userPhoneOrEmail.isNotBlank()) {
                syncFromCloud(userPhoneOrEmail)
            }
        }

    var userPhoneOrEmail: String
        get() = repository.userPhoneOrEmail
        set(value) {
            repository.userPhoneOrEmail = value
            _settingsVersion.value++
            if (isLoggedIn && value.isNotBlank()) {
                syncFromCloud(value)
            }
        }

    var isAppLockEnabled: Boolean
        get() = repository.isAppLockEnabled
        set(value) { repository.isAppLockEnabled = value; _settingsVersion.value++ }

    var appLockPin: String
        get() = repository.appLockPin
        set(value) { repository.appLockPin = value; _settingsVersion.value++ }

    private val _settingsVersion = MutableStateFlow(0)
    val settingsVersion = _settingsVersion.asStateFlow()

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _updateInfo = MutableStateFlow<Pair<String, String>?>(null)
    val updateInfo: StateFlow<Pair<String, String>?> = _updateInfo.asStateFlow()

    init {
        if (isLoggedIn && userPhoneOrEmail.isNotBlank()) {
            syncFromCloud(userPhoneOrEmail)
            loadCloudSettings(userPhoneOrEmail)
        }
        checkForAppUpdate()
    }

    private fun checkForAppUpdate() {
        viewModelScope.launch {
            val release = UpdateChecker.checkForLatestRelease(getApplication())
            if (release != null) {
                _updateInfo.value = release
            }
        }
    }

    fun dismissUpdate(tagName: String) {
        val prefs = getApplication<Application>().getSharedPreferences("tractor_book_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().putString("dismissed_update_version", tagName).apply()
        _updateInfo.value = null
    }

    fun unlockApp() {
        _isUnlocked.value = true
    }

    private val _isTimerRunning = MutableStateFlow(false)
    val isTimerRunning: StateFlow<Boolean> = _isTimerRunning.asStateFlow()

    private val _timerSeconds = MutableStateFlow(0L)
    val timerSeconds: StateFlow<Long> = _timerSeconds.asStateFlow()

    private val _timerWorkType = MutableStateFlow("Rotavator")
    val timerWorkType: StateFlow<String> = _timerWorkType.asStateFlow()

    private val _timerRate = MutableStateFlow(repository.defaultRate)
    val timerRate: StateFlow<Double> = _timerRate.asStateFlow()

    private var timerJob: Job? = null

    fun setTimerWorkType(workType: String) {
        _timerWorkType.value = workType
    }

    fun setTimerRate(rate: Double) {
        _timerRate.value = rate
    }

    fun startTimer() {
        if (_isTimerRunning.value) return
        _isTimerRunning.value = true
        timerJob = viewModelScope.launch(Dispatchers.Default) {
            while (_isTimerRunning.value) {
                delay(1000L)
                _timerSeconds.value++
            }
        }
    }

    fun pauseTimer() {
        _isTimerRunning.value = false
        timerJob?.cancel()
    }

    fun resetTimer() {
        _isTimerRunning.value = false
        timerJob?.cancel()
        _timerSeconds.value = 0L
    }

    fun syncFromCloud(userKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val cloudEntries = firestoreSync.fetchAllTransactions(userKey)
            if (cloudEntries.isNotEmpty()) {
                for (entry in cloudEntries) {
                    repository.insert(entry)
                }
            }
        }
    }

    fun manualSyncCloud() {
        if (isLoggedIn && userPhoneOrEmail.isNotBlank()) {
            syncFromCloud(userPhoneOrEmail)
            // Also upload all local entries to cloud to ensure two-way sync
            viewModelScope.launch(Dispatchers.IO) {
                for (entry in entries.value) {
                    firestoreSync.uploadTransaction(userPhoneOrEmail, entry)
                }
            }
        }
    }

    fun saveCloudSettings() {
        if (isLoggedIn && userPhoneOrEmail.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                firestoreSync.saveSettingsToCloud(
                    userId = userPhoneOrEmail,
                    ownerName = ownerName,
                    ownerPhone = ownerPhone,
                    tractorNumber = tractorNumber,
                    upiId = upiId,
                    defaultRate = defaultRate
                )
            }
        }
    }

    private fun loadCloudSettings(userKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val settings = firestoreSync.fetchSettingsFromCloud(userKey)
            if (settings != null) {
                if (settings.containsKey("ownerName")) ownerName = settings["ownerName"] as? String ?: ownerName
                if (settings.containsKey("ownerPhone")) ownerPhone = settings["ownerPhone"] as? String ?: ownerPhone
                if (settings.containsKey("tractorNumber")) tractorNumber = settings["tractorNumber"] as? String ?: tractorNumber
                if (settings.containsKey("upiId")) upiId = settings["upiId"] as? String ?: upiId
                if (settings.containsKey("defaultRate")) defaultRate = (settings["defaultRate"] as? Number)?.toDouble() ?: defaultRate
            }
        }
    }

    fun addEntry(
        farmerName: String,
        village: String,
        mobileNumber: String,
        workType: String,
        date: Long,
        durationMinutes: Int,
        ratePerHour: Double,
        paidAmount: Double,
        paymentMode: String,
        notes: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val totalBill = (durationMinutes / 60.0) * ratePerHour
            val roundedBill = kotlin.math.round(totalBill * 100.0) / 100.0
            val entry = WorkEntryEntity(
                farmerName = farmerName.trim(),
                village = village.trim(),
                mobileNumber = mobileNumber.trim(),
                workType = workType,
                date = date,
                durationMinutes = durationMinutes,
                ratePerHour = ratePerHour,
                totalBill = roundedBill,
                paidAmount = paidAmount,
                paymentMode = paymentMode,
                notes = notes
            )
            val id = repository.insert(entry)
            if (isLoggedIn && userPhoneOrEmail.isNotBlank()) {
                val savedEntry = entry.copy(id = id)
                firestoreSync.uploadTransaction(userPhoneOrEmail, savedEntry)
            }
        }
    }

    fun updateEntry(entry: WorkEntryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.update(entry)
            if (isLoggedIn && userPhoneOrEmail.isNotBlank()) {
                firestoreSync.uploadTransaction(userPhoneOrEmail, entry)
            }
        }
    }

    fun deleteEntry(entry: WorkEntryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.delete(entry)
            if (isLoggedIn && userPhoneOrEmail.isNotBlank()) {
                firestoreSync.deleteTransaction(userPhoneOrEmail, entry.id)
            }
        }
    }

    fun recordPayment(entry: WorkEntryEntity, additionalPaid: Double, mode: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val newPaid = entry.paidAmount + additionalPaid
            val updated = entry.copy(
                paidAmount = newPaid,
                paymentMode = if (newPaid >= entry.totalBill) mode else entry.paymentMode
            )
            repository.update(updated)
            if (isLoggedIn && userPhoneOrEmail.isNotBlank()) {
                firestoreSync.uploadTransaction(userPhoneOrEmail, updated)
            }
        }
    }

    fun exportBackupJson(): String {
        val jsonArray = JSONArray()
        for (e in entries.value) {
            val obj = JSONObject().apply {
                put("id", e.id)
                put("farmerName", e.farmerName)
                put("village", e.village)
                put("mobileNumber", e.mobileNumber)
                put("workType", e.workType)
                put("date", e.date)
                put("durationMinutes", e.durationMinutes)
                put("ratePerHour", e.ratePerHour)
                put("totalBill", e.totalBill)
                put("paidAmount", e.paidAmount)
                put("paymentMode", e.paymentMode)
                put("notes", e.notes)
                put("timestamp", e.timestamp)
            }
            jsonArray.put(obj)
        }
        val root = JSONObject().apply {
            put("ownerName", ownerName)
            put("ownerPhone", ownerPhone)
            put("tractorNumber", tractorNumber)
            put("upiId", upiId)
            put("defaultRate", defaultRate)
            put("entries", jsonArray)
        }
        return root.toString(2)
    }

    fun importBackupJson(jsonStr: String): Boolean {
        return try {
            val root = JSONObject(jsonStr)
            if (root.has("ownerName")) ownerName = root.getString("ownerName")
            if (root.has("ownerPhone")) ownerPhone = root.getString("ownerPhone")
            if (root.has("tractorNumber")) tractorNumber = root.getString("tractorNumber")
            if (root.has("upiId")) upiId = root.getString("upiId")
            if (root.has("defaultRate")) defaultRate = root.getDouble("defaultRate")

            val arr = root.getJSONArray("entries")
            viewModelScope.launch(Dispatchers.IO) {
                repository.deleteAll()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val entry = WorkEntryEntity(
                        farmerName = obj.optString("farmerName"),
                        village = obj.optString("village"),
                        mobileNumber = obj.optString("mobileNumber"),
                        workType = obj.optString("workType"),
                        date = obj.optLong("date", System.currentTimeMillis()),
                        durationMinutes = obj.optInt("durationMinutes"),
                        ratePerHour = obj.optDouble("ratePerHour"),
                        totalBill = obj.optDouble("totalBill"),
                        paidAmount = obj.optDouble("paidAmount"),
                        paymentMode = obj.optString("paymentMode", "Cash"),
                        notes = obj.optString("notes", ""),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                    repository.insert(entry)
                    if (isLoggedIn && userPhoneOrEmail.isNotBlank()) {
                        firestoreSync.uploadTransaction(userPhoneOrEmail, entry)
                    }
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
