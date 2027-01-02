package com.example.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudConfig
import com.example.data.FirestoreSyncManager
import com.example.data.TractorRepository
import com.example.data.WorkEntryEntity
import com.example.data.AppLanguages
import com.example.data.WorkRates
import com.example.data.PaymentEvent
import com.example.data.FarmerPayments
import com.example.data.PaymentCorrections
import com.example.data.DieselExpense
import com.example.data.PendingHisabStore
import com.example.data.FieldEvidence
import com.example.data.BusinessRecord
import com.example.data.BusinessReminders
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.text.DateFormat
import java.util.Date
import java.util.UUID

class TractorViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val legacy = TractorRepository(app)
    private val cloud = FirestoreSyncManager()
    private val pendingStore = PendingHisabStore(app)
    private var pendingDrafts = emptyList<PendingHisabStore.Draft>()
    private var serverEntries = emptyList<WorkEntryEntity>()
    private var serverHistories = emptyMap<Long,List<PaymentEvent>>()
    private var pendingSyncJob: Job? = null
    private var pendingError = false
    private val _pendingIds = MutableStateFlow<Set<Long>>(emptySet())
    val pendingIds = _pendingIds.asStateFlow()
    private val receiptWait = mutableMapOf<Pair<String,String>,String>()
    private val _farmerPaymentPending = MutableStateFlow<Set<Pair<String,String>>>(emptySet())
    val farmerPaymentPending = _farmerPaymentPending.asStateFlow()
    private var config: CloudConfig.Config? = null
    private var auth: FirebaseAuth? = null
    private var authListener: FirebaseAuth.AuthStateListener? = null
    private var entriesListener: ListenerRegistration? = null
    private var settingsListener: ListenerRegistration? = null
    private var dieselListener: ListenerRegistration? = null
    private val _histories = MutableStateFlow<Map<Long,List<PaymentEvent>>>(emptyMap())
    val histories = _histories.asStateFlow()
    private val _dieselExpenses = MutableStateFlow<List<DieselExpense>>(emptyList())
    val dieselExpenses = _dieselExpenses.asStateFlow()
    private var dieselCached = true
    private var dieselPending = false
    private val _configured = MutableStateFlow(false)
    val configured = _configured.asStateFlow()
    private val _user = MutableStateFlow<FirebaseUser?>(null)
    val user = _user.asStateFlow()
    private val _entries = MutableStateFlow<List<WorkEntryEntity>>(emptyList())
    val entries = _entries.asStateFlow()
    val legacyCount = legacy.allEntries.map { it.size }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    private val _message = MutableStateFlow("")
    val message = _message.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _status = MutableStateFlow("Waiting for login")
    val syncStatus = _status.asStateFlow()
    private val _lastSync = MutableStateFlow("")
    val lastSync = _lastSync.asStateFlow()
    private val _dataReady = MutableStateFlow(false)
    val dataReady = _dataReady.asStateFlow()
    private var recordsReady = false
    private var profileReady = false
    private var recordsCached = true
    private var profileCached = true
    private var recordsPending = false
    private var profilePending = false
    private var failed = false

    private val _business = MutableStateFlow<List<BusinessRecord>>(emptyList())
    val business = _business.asStateFlow()
    private val _reminderTarget=MutableStateFlow<String?>(null)
    val reminderTarget=_reminderTarget.asStateFlow()
    fun openReminder(id:String?) { _reminderTarget.value=id?.takeIf{it.matches(Regex("[A-Za-z0-9_-]{1,60}"))} }
    fun consumeReminder(){_reminderTarget.value=null}
    private val _deletedEntries = MutableStateFlow<List<WorkEntryEntity>>(emptyList())
    val deletedEntries = _deletedEntries.asStateFlow()
    private val _measuredBigha = MutableStateFlow<Double?>(null)
    val measuredBigha = _measuredBigha.asStateFlow()
    fun useMeasurement(area:Double) { _measuredBigha.value=area.takeIf(WorkRates::validArea) }
    fun clearMeasurement() { _measuredBigha.value=null }
    fun saveBusiness(record:BusinessRecord):Boolean {
        val uid=activeUid ?: return false
        if(!record.valid()) { reportMessage("सही जानकारी भरें।");return false }
        if(_business.value.size>=600 && _business.value.none{it.id==record.id}) {
            reportMessage("Business records की सीमा पूरी है; मौजूदा रिकॉर्ड edit करें।");return false
        }
        return try {
            val task=cloud.saveProfile(uid,mapOf("business" to mapOf(record.id to record.toMap())))
            profilePending=true;refreshStatus()
            task.addOnFailureListener { if(activeUid==uid){ failed=true;refreshStatus();reportMessage("Business record sync failed: ${it.localizedMessage}") } }
            true
        } catch(e:Exception){ reportMessage("Business record save failed: ${e.localizedMessage}");false }
    }
    fun restoreEntry(id:Long) {
        val uid=activeUid ?: return
        if(_deletedEntries.value.none{it.id==id})return
        observeWrite(uid,cloud.setDeleted(uid,id,0L))
    }
    private val _settingsVersion = MutableStateFlow(0)
    val settingsVersion = _settingsVersion.asStateFlow()
    private val prefs = app.getSharedPreferences("verified_cloud_local", Context.MODE_PRIVATE)
    private val _appLanguage = MutableStateFlow(prefs.getString("app_language","hi")?.takeIf { it in AppLanguages.names } ?: "hi")
    val appLanguage = _appLanguage.asStateFlow()
    fun setAppLanguage(code: String) {
        if(code in AppLanguages.names) {
            prefs.edit().putString("app_language",code).apply()
            _appLanguage.value=code
        }
    }

    private var activeUid: String? = null
    private var profile: Map<String, Any> = emptyMap()
    private fun change(key: String, v: Any) { profile = profile + (key to v); _settingsVersion.value++ }
    var ownerName: String
        get() = profile["ownerName"] as? String ?: ""
        set(v) = change("ownerName", v)
    var ownerPhone: String
        get() = profile["ownerPhone"] as? String ?: ""
        set(v) = change("ownerPhone", com.example.data.PhoneNumbers.saved(v))
    var tractorNumber: String
        get() = profile["tractorNumber"] as? String ?: ""
        set(v) = change("tractorNumber", v)
    var upiId: String
        get() = profile["upiId"] as? String ?: ""
        set(v) = change("upiId", v)
    var defaultRate: Double
        get() = (profile["defaultRate"] as? Number)?.toDouble() ?: 1000.0
        set(v) = change("defaultRate", v)
    val bighaMode: Boolean get() = profile["bighaMode"] as? Boolean ?: false
    val bighaRate: Double? get() = (profile["bighaRate"] as? Number)?.toDouble()?.takeIf(WorkRates::isValid)
    fun saveBighaSettings(enabled: Boolean, rate: Double?) {
        val uid=activeUid ?: return
        if(rate!=null && !WorkRates.isValid(rate)) { reportMessage("Enter a valid bigha rate."); return }
        if(enabled!=bighaMode && (_isTimerRunning.value || _timerSeconds.value>0)) { reportMessage("पहले चालू टाइमर का हिसाब save या reset करें।"); return }
        val data=mapOf<String,Any>("bighaMode" to enabled,"bighaRate" to (rate ?: -1.0))
        profile=profile+data; _settingsVersion.value++
        val task=cloud.saveProfile(uid,data); profilePending=true; refreshStatus()
        task.addOnFailureListener { if(activeUid==uid) { failed=true; refreshStatus(); reportMessage("Billing settings sync failed: ${it.localizedMessage}") } }
    }
    fun rateForWorkType(type: String): Double = WorkRates.rate(type, profile["workRates"] as? Map<*, *>, defaultRate)
    fun workRateDefaults(): Map<String, Double> = WorkRates.defaults.keys.associateWith(::rateForWorkType)
    fun saveWorkRates(rates: Map<String, Double>) {
        val uid = activeUid ?: return
        if (rates.keys != WorkRates.defaults.keys || rates.values.any { !WorkRates.isValid(it) }) {
            _message.value = "Enter a valid rate for every work type."; return
        }
        change("workRates", rates.toMap())
        if (!timerRateEdited && !_isTimerRunning.value && _timerSeconds.value == 0L) {
            _timerRate.value = rateForWorkType(_timerWorkType.value)
        }
        val task = cloud.saveProfile(uid, mapOf("workRates" to rates.toMap()))
        profilePending = true; refreshStatus()
        task.addOnSuccessListener { if (activeUid == uid) _message.value = "Work rates saved to cloud." }
            .addOnFailureListener { if (activeUid == uid) { failed = true; refreshStatus(); _message.value = "Work rates not saved: ${it.localizedMessage}" } }
    }
    val isLoggedIn get() = _user.value != null
    val userPhoneOrEmail get() = _user.value?.email.orEmpty()
    val projectId get() = config?.options?.projectId.orEmpty()

    private fun lockKey(s: String) = "${activeUid ?: "none"}:$s"
    var isAppLockEnabled: Boolean
        get() = prefs.getBoolean(lockKey("enabled"), false)
        set(v) { prefs.edit().putBoolean(lockKey("enabled"), v).apply(); _settingsVersion.value++ }
    private fun pinHash(pin: String, salt: ByteArray): ByteArray {
        val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 120000, 256)
        return try { javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }
    fun setAppPin(pin: String) {
        require(pin.length in 4..6 && pin.all { it in '0'..'9' })
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val flags = android.util.Base64.NO_WRAP
        prefs.edit().putString(lockKey("salt"),android.util.Base64.encodeToString(salt,flags))
            .putString(lockKey("hash"),android.util.Base64.encodeToString(pinHash(pin,salt),flags))
            .remove(lockKey("pin")).remove(lockKey("fails")).remove(lockKey("retry")).apply()
    }
    fun checkPin(pin: String): Boolean {
        if (System.currentTimeMillis() < prefs.getLong(lockKey("retry"),0)) return false
        val hash = prefs.getString(lockKey("hash"),null)
        val salt = prefs.getString(lockKey("salt"),null)
        val matches = if (hash != null && salt != null) runCatching {
            java.security.MessageDigest.isEqual(pinHash(pin,android.util.Base64.decode(salt,android.util.Base64.NO_WRAP)),android.util.Base64.decode(hash,android.util.Base64.NO_WRAP))
        }.getOrDefault(false) else prefs.getString(lockKey("pin"),null) == pin
        if (matches) {
            if (hash == null) setAppPin(pin)
            prefs.edit().remove(lockKey("fails")).remove(lockKey("retry")).apply()
        } else {
            val count = prefs.getInt(lockKey("fails"),0)+1
            val edit = prefs.edit().putInt(lockKey("fails"),count)
            if (count >= 5) edit.putLong(lockKey("retry"),System.currentTimeMillis()+30000).putInt(lockKey("fails"),0)
            edit.apply()
        }
        return matches
    }
    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked = _isUnlocked.asStateFlow()
    fun unlockApp() { _isUnlocked.value = true }
    fun relockApp() { if (isAppLockEnabled) _isUnlocked.value = false }


    fun configure(raw: String) {
        runCatching { startFirebase(CloudConfig.import(app, raw)) }
            .onFailure { _message.value = it.message ?: "Invalid configuration" }
    }
    private fun startFirebase(c: CloudConfig.Config) {
        CloudConfig.initialize(app, c)
        config = c
        _configured.value = true
        _message.value = ""
        val a = FirebaseAuth.getInstance()
        auth = a
        authListener?.let { a.removeAuthStateListener(it) }
        authListener = FirebaseAuth.AuthStateListener { state ->
            val u = state.currentUser
            // Only Google's verified provider may enter the accounting interface.
            if (u != null && u.providerData.none { it.providerId == "google.com" }) {
                state.signOut()
                switchAccount(null)
            } else switchAccount(u)
        }.also(a::addAuthStateListener)
    }
    fun signIn(activity: Activity) {
        if (_busy.value) return
        val client = config?.webClientId ?: return
        viewModelScope.launch {
            _busy.value = true; _message.value = ""
            try {
                val manager = CredentialManager.create(activity)
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(GetSignInWithGoogleOption.Builder(client).build()).build()
                val result = manager.getCredential(activity, request).credential
                require(result is CustomCredential && result.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Select a Google account." }
                val token = GoogleIdTokenCredential.createFrom(result.data).idToken
                auth!!.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
            } catch (e: GetCredentialCancellationException) {
                _message.value = "Google login cancelled."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _message.value = "Google Sign-In failed: ${e.localizedMessage ?: "Check Firebase and internet."}" }
            finally { _busy.value = false }
        }
    }
    private fun switchAccount(u: FirebaseUser?, force: Boolean = false) {
        if (!force && u?.uid == activeUid && u != null) { _user.value = u; return }
        pendingSyncJob?.cancel(); pendingSyncJob = null; pendingError = false
        pendingDrafts = emptyList(); serverEntries = emptyList(); serverHistories = emptyMap(); _pendingIds.value = emptySet()
        receiptWait.clear(); _farmerPaymentPending.value = emptySet()
        entriesListener?.remove(); settingsListener?.remove(); dieselListener?.remove()
        entriesListener = null; settingsListener = null; dieselListener = null
        _histories.value = emptyMap(); _dieselExpenses.value = emptyList(); dieselCached = true; dieselPending = false
        if(u==null || (activeUid!=null && activeUid!=u.uid)) { BusinessReminders.clear(app); if(activeUid!=null) consumeReminder() }
        _business.value=emptyList(); _deletedEntries.value=emptyList(); _measuredBigha.value=null
        activeUid = u?.uid
        _user.value = u
        _entries.value = emptyList(); profile = emptyMap(); _settingsVersion.value++
        _lastSync.value = ""; recordsReady = false; profileReady = false; recordsCached = true; profileCached = true
        recordsPending = false; profilePending = false; failed = false; _dataReady.value = false
        _isUnlocked.value = false; resetTimer(); _timerWorkType.value = "Rotavator"; _timerCustomName.value = ""; timerRateEdited = false; _timerRate.value = rateForWorkType(_timerWorkType.value)
        if (u == null) { _status.value = "Waiting for login"; return }
        val uid = u.uid
        pendingDrafts = pendingStore.load(uid)
        publishLedger()
        _status.value = "Connecting to cloud…"
        val err: (Exception) -> Unit = { e ->
            if (activeUid == uid) { failed = true; refreshStatus(); _message.value = e.localizedMessage ?: "Cannot read cloud records" }
        }
        entriesListener = cloud.observeEntries(uid, { snapshot ->
            if (activeUid == uid) {
                serverEntries = snapshot.entries
                serverHistories = snapshot.histories
                publishLedger()
                recordsCached = snapshot.cached; recordsPending = snapshot.pending
                recordsReady = !snapshot.cached || snapshot.entries.isNotEmpty() || pendingDrafts.isNotEmpty() || prefs.getBoolean("$uid:restored",false)
                refreshStatus()
            }
        }, err)
        dieselListener = cloud.observeDiesel(uid, { list, cached, pending ->
            if (activeUid == uid) { _dieselExpenses.value = list; dieselCached = cached; dieselPending = pending; refreshStatus() }
        }, err)
        settingsListener = cloud.observeProfile(uid, { data, cached, pending ->
            if (activeUid == uid) {
                if(data != null) profile = data
                _business.value=BusinessRecord.parseAll(profile["business"])
                if(data!=null || !cached) BusinessReminders.sync(app,uid,_business.value)
                profileCached = cached; profilePending = pending
                profileReady = !cached || data != null || prefs.getBoolean("$uid:restored", false)
                _settingsVersion.value++
                if (!timerRateEdited && !_isTimerRunning.value && _timerSeconds.value == 0L) _timerRate.value = rateForWorkType(_timerWorkType.value)
                refreshStatus()
            }
        }, err)
        ensurePendingSync(uid)
    }
    private fun publishLedger() {
        val ids = serverEntries.map { it.id }.toSet()
        val unsynced = pendingDrafts.filter { it.entry.id !in ids }
        _deletedEntries.value=serverEntries.filter { it.deletedAt>0 }.sortedByDescending { it.deletedAt }
        _entries.value = (serverEntries.filter { it.deletedAt==0L } + unsynced.map { it.entry }).sortedWith(compareByDescending<WorkEntryEntity> { it.date }.thenByDescending { it.timestamp })
        _histories.value = serverHistories.filterKeys { id -> _deletedEntries.value.none { it.id==id } } + unsynced.associate { it.entry.id to it.payments }
        _pendingIds.value = pendingDrafts.map { it.entry.id }.toSet()
        if (receiptWait.isNotEmpty()) {
            val visibleReceipts = _histories.value.values.asSequence().flatten().mapNotNull { it.receiptId }.toSet()
            receiptWait.entries.removeAll { it.value in visibleReceipts }
            _farmerPaymentPending.value = receiptWait.keys.toSet()
        }
    }
    private fun ensurePendingSync(uid: String) {
        if (pendingSyncJob?.isActive == true || activeUid != uid || pendingDrafts.isEmpty()) return
        pendingSyncJob = viewModelScope.launch {
            while (activeUid == uid && pendingDrafts.isNotEmpty()) {
                val draft = pendingDrafts.first()
                try {
                    cloud.createIfMissing(uid,draft.entry,draft.payments)
                    if (activeUid != uid) return@launch
                    if (!pendingStore.remove(uid,draft.entry.id)) {
                        pendingError = true; refreshStatus(); delay(20000); continue
                    }
                    // Keep the confirmed record visible until the snapshot arrives.
                    if (serverEntries.none { it.id == draft.entry.id }) {
                        serverEntries = serverEntries + draft.entry
                        serverHistories = serverHistories + (draft.entry.id to draft.payments)
                    }
                    pendingDrafts = pendingDrafts.filter { it.entry.id != draft.entry.id }
                    pendingError = false
                    publishLedger(); refreshStatus()
                    if (pendingDrafts.isEmpty()) _message.value = "Hisab saved and synced."
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    if (activeUid != uid) return@launch
                    pendingError = true; refreshStatus()
                    _message.value = "Hisab phone में सुरक्षित है। Cloud sync बाकी: ${e.localizedMessage ?: "Check internet"}"
                    delay(20000)
                }
            }
        }
    }
    private fun refreshStatus() {
        _dataReady.value = recordsReady && profileReady
        _status.value = when {
            pendingDrafts.isNotEmpty() -> if (pendingError) "${pendingDrafts.size} hisab saved on phone • sync pending" else "${pendingDrafts.size} hisab saved on phone • syncing"
            failed -> "Sync error"
            recordsPending || profilePending || dieselPending -> "Pending cloud sync"
            recordsCached || profileCached || dieselCached -> "Offline / local cache"
            else -> "Synced"
        }
        if (_status.value == "Synced" && _dataReady.value) {
            activeUid?.let { prefs.edit().putBoolean("$it:restored",true).apply() }
            _lastSync.value = DateFormat.getDateTimeInstance().format(Date())
        }
    }
    fun clearMessage() { _message.value = "" }
    fun reportMessage(s: String) { _message.value = s }

    fun manualSyncCloud() {
        val uid = activeUid ?: return
        if (_busy.value) return
        ensurePendingSync(uid)
        viewModelScope.launch {
            _busy.value = true; _status.value = "Syncing…"
            try {
                withTimeout(12000) { cloud.verifySync(uid) }
                if (failed || !_dataReady.value) switchAccount(_user.value, true) else { failed = false; refreshStatus() }; _message.value = if (pendingDrafts.isNotEmpty()) "Hisab phone में सुरक्षित है। Cloud sync अभी बाकी है।" else "Cloud connection verified."
            } catch (e: TimeoutCancellationException) {
                _status.value = "Pending / offline"; _message.value = "Cloud has not confirmed sync yet. Keep this app installed."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { failed = true; refreshStatus(); _message.value = e.localizedMessage ?: "Sync failed" }
            finally { _busy.value = false }
        }
    }
    fun logout(activity: Activity) {
        val uid = activeUid ?: return
        if (_busy.value) return
        if (pendingDrafts.isNotEmpty()) { ensurePendingSync(uid); _message.value = "पहले बाकी हिसाब Cloud में sync होने दें।"; return }
        viewModelScope.launch {
            _busy.value = true
            try {
                // Never discard local pending records on account switch.
                withTimeout(10000) { cloud.verifySync(uid) }
                runCatching { CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest()) }
                auth?.signOut()
                switchAccount(null)
            } catch (e: TimeoutCancellationException) { _message.value = "Connect to internet and sync before logging out. Your entries are still on this device." }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { _message.value = "Logout paused: ${e.localizedMessage}" }
            finally { _busy.value = false }
        }
    }
    private fun observeWrite(uid: String, task: Task<Void>) {
        recordsPending = true; refreshStatus()
        task.addOnSuccessListener { if (activeUid == uid) { failed = false; refreshStatus() } }
            .addOnFailureListener { if (activeUid == uid) { failed = true; refreshStatus(); _message.value = "Cloud write rejected: ${it.localizedMessage}" } }
    }
    private fun profileData(): Map<String, Any> = mapOf("ownerName" to ownerName,"ownerPhone" to ownerPhone,"tractorNumber" to tractorNumber,"upiId" to upiId,"defaultRate" to defaultRate)
    fun saveCloudSettings() {
        val uid = activeUid ?: return
        val task = cloud.saveProfile(uid, profileData())
        profilePending = true; refreshStatus()
        task.addOnFailureListener { if (activeUid == uid) { failed = true; refreshStatus(); _message.value = "Profile not saved: ${it.localizedMessage}" } }
    }

    private val _isTimerRunning = MutableStateFlow(false)
    val isTimerRunning = _isTimerRunning.asStateFlow()
    private val _timerSeconds = MutableStateFlow(0L)
    val timerSeconds = _timerSeconds.asStateFlow()
    private val _timerWorkType = MutableStateFlow("Rotavator")
    val timerWorkType = _timerWorkType.asStateFlow()
    private val _timerCustomName = MutableStateFlow("")
    val timerCustomName = _timerCustomName.asStateFlow()
    fun setTimerCustomName(name: String) {
        if(_timerWorkType.value==WorkRates.CUSTOM && name.length<=WorkRates.MAX_CUSTOM_NAME) _timerCustomName.value=name
    }
    private val _timerRate = MutableStateFlow(WorkRates.defaults.getValue("Rotavator"))
    val timerRate = _timerRate.asStateFlow()
    private val _timerTrolleyCount = MutableStateFlow(1)
    val timerTrolleyCount = _timerTrolleyCount.asStateFlow()
    fun setTimerTrolleyCount(count: Int) { if (WorkRates.validCount(count)) _timerTrolleyCount.value = count }
    private var timerJob: Job? = null
    private var timerRateEdited = false
    fun setTimerWorkType(workType: String) {
        if (workType !in WorkRates.types || workType == _timerWorkType.value || _isTimerRunning.value || _timerSeconds.value>0) return
        _timerWorkType.value = workType
        _timerCustomName.value = ""
        timerRateEdited = false
        _timerRate.value = rateForWorkType(workType)
    }
    fun setTimerRate(rate: Double) {
        if (WorkRates.isValid(rate)) { timerRateEdited = true; _timerRate.value = rate }
    }
    fun startTimer() {
        if (_isTimerRunning.value || WorkRates.isTrolley(_timerWorkType.value)) return
        _isTimerRunning.value = true
        val start = android.os.SystemClock.elapsedRealtime()
        val initial = _timerSeconds.value
        timerJob = viewModelScope.launch {
            while (_isTimerRunning.value) { _timerSeconds.value = initial + (android.os.SystemClock.elapsedRealtime()-start)/1000; delay(250) }
        }
    }
    fun pauseTimer() { _isTimerRunning.value = false; timerJob?.cancel() }
    fun resetTimer() { pauseTimer(); _timerSeconds.value = 0; _timerTrolleyCount.value = 1 }
    private fun newId(): Long = (SecureRandom().nextLong() and Long.MAX_VALUE).coerceAtLeast(1)
    fun addEntry(farmerName: String,village: String,mobileNumber: String,workType: String,date: Long,durationMinutes: Int,ratePerHour: Double,paidAmount: Double,paymentMode: String,notes: String,paymentDate: Long = date,trolleyCount: Int = 0,fieldPhoto: String = "",fieldLocation: String = "",areaBigha: Double = 0.0,tractorId:String="",driverId:String="",customerSignature:String=""): Boolean {
        val uid = activeUid ?: run { _message.value = "Google login required."; return false }
        if (farmerName.isBlank() || durationMinutes < 0 || !ratePerHour.isFinite() || ratePerHour < 0 || !paidAmount.isFinite() || paidAmount < 0 || !WorkRates.validQuantity(workType,durationMinutes,trolleyCount,areaBigha)) { _message.value = "किसान का नाम, समय/ट्रॉली संख्या, रेट और भुगतान जांचें।"; return false }
        if (!WorkRates.validNewType(workType)) { _message.value = "Custom काम का सही नाम लिखें या सूची से Work Type चुनें।"; return false }
        if (!FieldEvidence.valid(fieldPhoto,fieldLocation)) { _message.value = "खेत की फोटो या लोकेशन सही नहीं है।"; return false }
        val bill = WorkRates.entryBill(workType,durationMinutes,ratePerHour,trolleyCount,areaBigha)
        if (!bill.isFinite() || (WorkRates.isOldDue(workType) && paidAmount != 0.0)) { _message.value = "Invalid bill amount."; return false }
        val e = WorkEntryEntity(newId(),farmerName.trim(),village.trim(),com.example.data.PhoneNumbers.saved(mobileNumber),workType,date,if(trolleyCount>0) 0 else durationMinutes,ratePerHour,bill,paidAmount,paymentMode,notes,trolleyCount=trolleyCount,fieldPhoto=fieldPhoto,fieldLocation=fieldLocation,areaBigha=areaBigha,tractorId=tractorId,driverId=driverId,customerSignature=customerSignature)
        if(!valid(e)) { reportMessage("Invalid record or signature."); return false }
        val draft = PendingHisabStore.Draft(e,if (paidAmount > 0) listOf(PaymentEvent.create(paidAmount,paymentMode,paymentDate)) else emptyList())
        try {
            if (!pendingStore.put(uid,draft)) { _message.value = "फोन में हिसाब save नहीं हुआ। Storage जांचें।"; return false }
        } catch (e: Exception) { _message.value = "हिसाब save नहीं हुआ: ${e.localizedMessage}"; return false }
        pendingDrafts = pendingDrafts + draft
        publishLedger(); refreshStatus()
        _message.value = "हिसाब फोन में save हो गया। Cloud sync जारी है।"
        ensurePendingSync(uid)
        return true
    }
    fun updateEntry(entry: WorkEntryEntity): Boolean {
        val uid = activeUid ?: return false
        if (entry.id in _pendingIds.value) { _message.value = "पहले इस हिसाब का Cloud sync पूरा होने दें।"; return false }
        if (!valid(entry)) { _message.value = "Invalid record."; return false }
        return try { observeWrite(uid,cloud.updateDetails(uid,entry.copy(mobileNumber=com.example.data.PhoneNumbers.saved(entry.mobileNumber)))); true } catch (e: Exception) { _message.value = "Update failed: ${e.localizedMessage}"; false }
    }
    fun deleteEntry(entry: WorkEntryEntity) {
        val uid = activeUid ?: return
        if (entry.id in _pendingIds.value) { _message.value = "पहले इस हिसाब का Cloud sync पूरा होने दें।"; return }
        if((entry.farmerName.trim() to entry.village.trim()) in _farmerPaymentPending.value){reportMessage("पहले भुगतान sync पूरा करें।");return}
        observeWrite(uid,cloud.setDeleted(uid,entry.id,System.currentTimeMillis()))
    }
    fun deleteFarmer(name:String,village:String):Boolean {
        val uid=activeUid ?: return false
        val key=name.trim() to village.trim()
        val list=_entries.value.filter{it.farmerName.trim()==key.first && it.village.trim()==key.second}
        if(list.isEmpty())return false
        if(list.size>400 || list.any{it.id in _pendingIds.value} || key in _farmerPaymentPending.value){
            reportMessage("पहले Cloud sync पूरा करें। 400 से अधिक हिसाब हों तो अलग-अलग हटाएँ।");return false
        }
        return try{observeWrite(uid,cloud.deleteEntries(uid,list.map{it.id}));true}
        catch(e:Exception){reportMessage("खाता नहीं हटाया गया: "+e.localizedMessage);false}
    }
    suspend fun deleteFarmerPayment(receipt:FarmerPayments.Receipt):String? {
        val uid=activeUid ?: return "Google login required."
        val key=receipt.farmerName to receipt.village
        val farmerEntries=_entries.value.filter{it.farmerName.trim()==key.first&&it.village.trim()==key.second}
        if(farmerEntries.any{it.id in _pendingIds.value} || key in _farmerPaymentPending.value)return "पहले Cloud sync पूरा करें।"
        val revision=UUID.randomUUID().toString()
        val source=farmerEntries.filter{e->receipt.parts.any{it.entryId==e.id}}
        if(PaymentCorrections.plan(source,_histories.value,receipt,0,receipt.mode,receipt.date,revision,true)==null)return "भुगतान बदल गया है। फिर से खोलें।"
        receiptWait[key]=revision;_farmerPaymentPending.value=receiptWait.keys.toSet()
        return try{
            cloud.correctPayment(uid,receipt,0,receipt.mode,receipt.date,source.map{it.id}.toSet(),revision,true)
            if(activeUid==uid)reportMessage("भुगतान हटा दिया गया। बकाया अपडेट हो गया।")
            null
        }catch(e:CancellationException){throw e}
        catch(e:Exception){"भुगतान नहीं हटाया गया। इंटरनेट और Cloud sync जांचें।"}
        finally{if(activeUid==uid&&receiptWait[key]==revision){receiptWait.remove(key);_farmerPaymentPending.value=receiptWait.keys.toSet()}}
    }
    fun recordFarmerPayment(name: String, village: String, receivedPaise: Long, mode: String, date: Long): Boolean {
        val uid=activeUid ?: run { reportMessage("Google login required."); return false }
        val key=name.trim() to village.trim()
        if (key in receiptWait) { reportMessage("पहला भुगतान दर्ज हो रहा है, थोड़ा रुकें।"); return false }
        if (mode !in listOf("Cash","UPI") || date<=0) { reportMessage("सही तारीख और भुगतान माध्यम चुनें।"); return false }
        val farmerEntries=_entries.value.filter { it.farmerName.trim()==key.first && it.village.trim()==key.second }
        if(farmerEntries.isEmpty()) { reportMessage("किसान का हिसाब नहीं मिला।"); return false }
        if(farmerEntries.any { it.id in _pendingIds.value }) { reportMessage("इस किसान के नए हिसाब का Cloud sync पूरा होने दें।"); return false }
        val plan=FarmerPayments.allocate(farmerEntries,receivedPaise)
            ?: run { reportMessage("रकम बकाया के अंदर रखें। बहुत अधिक हिसाब हों तो कम रकम में भुगतान दर्ज करें।"); return false }
        val receiptId=UUID.randomUUID().toString()
        receiptWait[key]=receiptId; _farmerPaymentPending.value=receiptWait.keys.toSet()
        fun release() {
            if(activeUid==uid && receiptWait[key]==receiptId) {
                receiptWait.remove(key); _farmerPaymentPending.value=receiptWait.keys.toSet()
            }
        }
        return try {
            val task=cloud.addFarmerPayment(uid,plan,receiptId,mode,date)
            observeWrite(uid,task)
            reportMessage("भुगतान दर्ज हो रहा है। Cloud sync की स्थिति देखें।")
            task.addOnSuccessListener { release(); if(activeUid==uid) reportMessage("भुगतान Cloud में सेव हो गया।") }
                .addOnFailureListener { release() }
            true
        } catch(e: Exception) { release(); reportMessage("भुगतान दर्ज नहीं हुआ: ${e.localizedMessage}"); false }
    }

    suspend fun editFarmerPayment(receipt: FarmerPayments.Receipt, receivedPaise: Long, mode: String, date: Long): String? {
        val uid = activeUid ?: return "Google login required."
        val key = receipt.farmerName to receipt.village
        val farmerEntries = _entries.value.filter { it.farmerName.trim()==key.first && it.village.trim()==key.second }
        if (farmerEntries.any { it.id in _pendingIds.value } || key in _farmerPaymentPending.value)
            return "पहले इस किसान के हिसाब और भुगतान का Cloud sync पूरा होने दें।"
        val revision = UUID.randomUUID().toString()
        val original = PaymentCorrections.originalPaise(receipt) ?: return "भुगतान नहीं मिला।"
        val increaseGrouped = receipt.parts.firstOrNull()?.event?.receiptId != null && receivedPaise > original
        val checkEntries = if (increaseGrouped) farmerEntries else farmerEntries.filter { e -> receipt.parts.any { it.entryId==e.id } }
        if (PaymentCorrections.plan(checkEntries,_histories.value,receipt,receivedPaise,mode,date,revision)==null)
            return "रकम या भुगतान की जानकारी बदल गई है। सही रकम लिखें और दोबारा खोलें।"
        return try {
            cloud.correctPayment(uid,receipt,receivedPaise,mode,date,checkEntries.map { it.id }.toSet(),revision)
            if (activeUid==uid) reportMessage("भुगतान बदलकर Cloud में सेव हो गया।")
            null
        } catch(e: CancellationException) { throw e }
        catch(e: Exception) { "भुगतान नहीं बदला। इंटरनेट और Cloud sync जांचें। " + (e.localizedMessage ?: "") }
    }

    fun recordPayment(entry: WorkEntryEntity, additionalPaid: Double, mode: String, date: Long = System.currentTimeMillis()) {
        val uid = activeUid ?: return
        if (entry.id in _pendingIds.value) { _message.value = "पहले इस हिसाब का Cloud sync पूरा होने दें।"; return }
        if (!additionalPaid.isFinite() || additionalPaid <= 0) { _message.value = "Invalid payment amount."; return }
        observeWrite(uid, cloud.addPayment(uid,entry.id,PaymentEvent.create(additionalPaid,mode,date)))
    }

    val dieselRate:Double get()=(profile["dieselRate"] as? Number)?.toDouble()?.takeIf{it.isFinite() && it>0} ?: 0.0
    fun saveDiesel(id: Long?, date: Long, amount: Double, liters: Double, note: String,rate:Double=0.0) {
        val uid = activeUid ?: return
        val e = DieselExpense(id ?: newId(),date,amount,if(rate>0) DieselExpense.calculateLiters(amount,rate) ?: return else liters,note.trim(),rate)
        if (!e.valid()) { reportMessage("Invalid diesel expense"); return }
        observeDieselWrite(uid,cloud.saveDiesel(uid,e))
        if(rate>0 && id==null) { change("dieselRate",rate); val task=cloud.saveProfile(uid,mapOf("dieselRate" to rate)); profilePending=true;refreshStatus();task.addOnFailureListener { if(activeUid==uid) reportMessage("डीजल रेट sync नहीं हुआ।") } }
    }
    fun deleteDiesel(e: DieselExpense) {
        val uid = activeUid ?: return
        observeDieselWrite(uid,cloud.deleteDiesel(uid,e.id))
    }
    private fun observeDieselWrite(uid: String, task: Task<Void>) {
        dieselPending = true; refreshStatus()
        task.addOnFailureListener { if (activeUid == uid) { failed = true; refreshStatus(); reportMessage("Diesel sync failed: ${it.localizedMessage}") } }
    }
    private fun exportList(list: List<WorkEntryEntity>, p: Map<String, Any>, version: Int): String {
        val arr = JSONArray()
        list.forEach { e -> arr.put(JSONObject().apply {
            put("id",e.id); put("farmerName",e.farmerName); put("village",e.village); put("mobileNumber",e.mobileNumber)
            put("workType",e.workType); put("date",e.date); put("durationMinutes",e.durationMinutes); put("ratePerHour",e.ratePerHour); put("trolleyCount",e.trolleyCount)
            if (version >= 6) put("areaBigha",e.areaBigha)
            if (version>=7) { put("deletedAt",e.deletedAt);put("tractorId",e.tractorId);put("driverId",e.driverId);put("customerSignature",e.customerSignature) }
            if (version >= 5) { put("fieldPhoto",e.fieldPhoto); put("fieldLocation",e.fieldLocation) }
            if (version >= 3) put("payments",JSONArray((_histories.value[e.id] ?: serverHistories[e.id]).orEmpty().map { JSONObject(it.toMap()) }))
            put("totalBill",e.totalBill); put("paidAmount",e.paidAmount); put("paymentMode",e.paymentMode); put("notes",e.notes); put("timestamp",e.timestamp)
        }) }
        return JSONObject(p).put("format_version",version).put("entries",arr).apply { if (version>=3) put("dieselExpenses",JSONArray(_dieselExpenses.value.map { JSONObject(it.toMap()) })) }.toString(2)
    }
    fun exportBackupJson(): String = exportList(entries.value + _deletedEntries.value, profileData() + ("workRates" to workRateDefaults()) + mapOf("dieselRate" to dieselRate,"bighaMode" to bighaMode,"bighaRate" to (bighaRate ?: -1.0),"business" to _business.value.associate { it.id to it.toMap() }),7)
    private fun legacyProfile() = mapOf("ownerName" to legacy.ownerName,"ownerPhone" to legacy.ownerPhone,"tractorNumber" to legacy.tractorNumber,"upiId" to legacy.upiId,"defaultRate" to legacy.defaultRate)
    suspend fun exportLegacyBackupJson(): String = exportList(legacy.allEntries.first(),legacyProfile(),1)
    private fun legacyId(e: WorkEntryEntity): Long = FirestoreSyncManager.deterministicId("legacy:${e.id}:${e.timestamp}:${e.date}:${e.farmerName}:${e.village}:${e.mobileNumber}:${e.workType}:${e.durationMinutes}:${e.ratePerHour}")
    private fun valid(e: WorkEntryEntity) = FieldEvidence.valid(e.fieldPhoto,e.fieldLocation) && e.customerSignature.length<=64000 && e.tractorId.length<=60 && e.driverId.length<=60 && e.deletedAt>=0 && e.farmerName.isNotBlank() && e.durationMinutes >= 0 && e.ratePerHour.isFinite() && e.ratePerHour >= 0 && e.totalBill.isFinite() && e.totalBill >= 0 && e.paidAmount.isFinite() && e.paidAmount >= 0 && WorkRates.validQuantity(e.workType,e.durationMinutes,e.trolleyCount,e.areaBigha,allowLegacy=true) && (!WorkRates.isOldDue(e.workType) || (e.totalBill>0 && WorkRates.entryBill(e.workType,0,e.ratePerHour)==e.totalBill))
    private fun importEntries(uid: String, list: List<WorkEntryEntity>, p: Map<String,Any>?, history: Map<Long,List<PaymentEvent>> = emptyMap(), expenses: List<DieselExpense> = emptyList()) {
        if (_busy.value) return
        require(list.all(::valid)) { "Backup has invalid records; nothing imported." }
        viewModelScope.launch {
            _busy.value = true; _status.value = "Importing…"; _message.value = ""
            try {
                withTimeout(90000) { cloud.importMissing(uid,list,p,history,expenses) }
                failed = false; refreshStatus(); _message.value = "${list.size} records verified in cloud (existing IDs kept). Original backup retained."
            } catch (e: TimeoutCancellationException) { _message.value = "Import not fully confirmed. Re-import safely when online."; _status.value = "Import incomplete" }
            catch (e: CancellationException) { throw e }
            catch(e: Exception) { _message.value = "Import incomplete: ${e.localizedMessage}"; _status.value = "Import error" }
            finally { _busy.value = false }
        }
    }
    fun migrateLegacy() {
        val uid = activeUid ?: return
        viewModelScope.launch {
            val old = legacy.allEntries.first()
            if (old.isEmpty()) { _message.value = "No legacy work entries found."; return@launch }
            try { importEntries(uid,old.map { it.copy(id=legacyId(it)) },legacyProfile()) }
            catch(e: Exception) { _message.value=e.localizedMessage ?: "Invalid old data" }
        }
    }
    fun importBackupJson(jsonStr: String): Boolean {
        val uid = activeUid ?: return false
        return try {
            val root = JSONObject(jsonStr); val arr = root.getJSONArray("entries")
            val version=root.optInt("format_version",1)
            val list=(0 until arr.length()).map { i ->
                val o=arr.getJSONObject(i)
                val e=WorkEntryEntity(o.optLong("id",0),o.getString("farmerName"),o.optString("village"),o.optString("mobileNumber"),
                    o.getString("workType"),o.getLong("date"),o.getInt("durationMinutes"),o.getDouble("ratePerHour"),
                    o.getDouble("totalBill"),o.getDouble("paidAmount"),o.optString("paymentMode","Cash"),o.optString("notes"),o.optLong("timestamp",o.getLong("date")),o.optInt("trolleyCount",0),o.optString("fieldPhoto"),o.optString("fieldLocation"),o.optDouble("areaBigha",0.0),o.optLong("deletedAt",0L),o.optString("tractorId"),o.optString("driverId"),o.optString("customerSignature"))
                require(valid(e)); if (version>=2 && e.id > 0) e else e.copy(id=legacyId(e))
            }
            val backupProfile = mutableMapOf<String, Any>("ownerName" to root.optString("ownerName"),"ownerPhone" to root.optString("ownerPhone"),"tractorNumber" to root.optString("tractorNumber"),"upiId" to root.optString("upiId"),"defaultRate" to root.optDouble("defaultRate",1000.0))
            root.optJSONObject("workRates")?.let { saved ->
                val rates = WorkRates.defaults.keys.mapNotNull { type ->
                    val rate = saved.optDouble(type, Double.NaN)
                    if (WorkRates.isValid(rate)) type to rate else null
                }.toMap()
                if (rates.isNotEmpty()) backupProfile["workRates"] = rates
            }
            root.optJSONObject("business")?.let{obj->
                val restored=obj.keys().asSequence().mapNotNull{key->
                    val r=obj.optJSONObject(key)?:return@mapNotNull null
                    BusinessRecord.parse(r.keys().asSequence().associateWith{r.get(it)})
                }.take(600).associate{it.id to it.toMap()}
                if(restored.isNotEmpty())backupProfile["business"]=restored
            }
            if(root.has("dieselRate")) backupProfile["dieselRate"]=root.optDouble("dieselRate",0.0).takeIf{it.isFinite() && it>=0} ?: 0.0
            if(root.has("bighaMode")) backupProfile["bighaMode"] = root.optBoolean("bighaMode")
            if(root.has("bighaRate")) backupProfile["bighaRate"] = root.optDouble("bighaRate",-1.0).takeIf { it.isFinite() } ?: -1.0
            val history = list.indices.associate { i ->
                val a = arr.getJSONObject(i).optJSONArray("payments") ?: JSONArray()
                list[i].id to (0 until a.length()).map { j -> val o=a.getJSONObject(j); PaymentEvent.parse(o.keys().asSequence().associateWith { o.get(it) }) ?: error("Invalid payment") }
            }
            val a = root.optJSONArray("dieselExpenses") ?: JSONArray()
            val expenses = (0 until a.length()).map { j -> val o=a.getJSONObject(j); DieselExpense.parse(o.keys().asSequence().associateWith { o.get(it) }) ?: error("Invalid diesel expense") }
            importEntries(uid,list,backupProfile,history,expenses)
            true
        } catch(e:Exception){ _message.value = "Invalid backup: ${e.localizedMessage}"; false }
    }
    init {
        runCatching { CloudConfig.read(app) }.onSuccess { c -> c?.let { startFirebase(it) } }
            .onFailure { _message.value = it.message ?: "Invalid Firebase configuration" }
    }

    override fun onCleared() { pendingSyncJob?.cancel(); entriesListener?.remove(); settingsListener?.remove(); dieselListener?.remove(); authListener?.let { auth?.removeAuthStateListener(it) }; super.onCleared() }
}
