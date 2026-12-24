package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow

class TractorRepository(context: Context) {
    private val workDao = TractorDatabase.getDatabase(context).workDao()
    private val prefs: SharedPreferences = context.getSharedPreferences("tractor_book_prefs", Context.MODE_PRIVATE)

    val allEntries: Flow<List<WorkEntryEntity>> = workDao.getAllEntries()

    suspend fun insert(entry: WorkEntryEntity) = workDao.insertEntry(entry)
    suspend fun update(entry: WorkEntryEntity) = workDao.updateEntry(entry)
    suspend fun delete(entry: WorkEntryEntity) = workDao.deleteEntry(entry)
    suspend fun deleteAll() = workDao.deleteAll()

    // Settings & Profile
    var ownerName: String
        get() = prefs.getString("owner_name", "Suraj Kumar") ?: "Suraj Kumar"
        set(value) = prefs.edit().putString("owner_name", value).apply()

    var ownerPhone: String
        get() = prefs.getString("owner_phone", "9876543210") ?: "9876543210"
        set(value) = prefs.edit().putString("owner_phone", value).apply()

    var tractorNumber: String
        get() = prefs.getString("tractor_number", "HR-26-AB-1234") ?: "HR-26-AB-1234"
        set(value) = prefs.edit().putString("tractor_number", value).apply()

    var upiId: String
        get() = prefs.getString("upi_id", "tractorbook@paytm") ?: "tractorbook@paytm"
        set(value) = prefs.edit().putString("upi_id", value).apply()

    var defaultRate: Double
        get() = prefs.getFloat("default_rate", 600f).toDouble()
        set(value) = prefs.edit().putFloat("default_rate", value.toFloat()).apply()

    var isLoggedIn: Boolean
        get() = prefs.getBoolean("is_logged_in", false)
        set(value) = prefs.edit().putBoolean("is_logged_in", value).apply()

    var userPhoneOrEmail: String
        get() = prefs.getString("user_phone_email", "") ?: ""
        set(value) = prefs.edit().putString("user_phone_email", value).apply()

    // App Lock
    var isAppLockEnabled: Boolean
        get() = prefs.getBoolean("app_lock_enabled", false)
        set(value) = prefs.edit().putBoolean("app_lock_enabled", value).apply()

    var appLockPin: String
        get() = prefs.getString("app_lock_pin", "1234") ?: "1234"
        set(value) = prefs.edit().putString("app_lock_pin", value).apply()
}
