package com.example.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class FirestoreSyncManager(private val context: Context) {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore? by lazy {
        try {
            FirebaseFirestore.getInstance()
        } catch (e: Exception) {
            null
        }
    }

    val currentUserId: String?
        get() = auth.currentUser?.uid ?: auth.currentUser?.email

    suspend fun uploadTransaction(userId: String, entry: WorkEntryEntity) {
        try {
            db?.let { firestore ->
                val idStr = if (entry.id == 0L) System.currentTimeMillis().toString() else entry.id.toString()
                firestore.collection("users")
                    .document(userId)
                    .collection("transactions")
                    .document(idStr)
                    .set(entry)
                    .await()

                // Also update farmer record under users/{userId}/farmers/{farmerId}
                val farmerId = "${entry.farmerName.trim().lowercase()}_${entry.village.trim().lowercase()}"
                val farmerData = mapOf(
                    "farmerName" to entry.farmerName,
                    "village" to entry.village,
                    "mobileNumber" to entry.mobileNumber,
                    "lastUpdated" to System.currentTimeMillis()
                )
                firestore.collection("users")
                    .document(userId)
                    .collection("farmers")
                    .document(farmerId)
                    .set(farmerData, com.google.firebase.firestore.SetOptions.merge())
                    .await()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun deleteTransaction(userId: String, entryId: Long) {
        try {
            db?.let { firestore ->
                firestore.collection("users")
                    .document(userId)
                    .collection("transactions")
                    .document(entryId.toString())
                    .delete()
                    .await()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun fetchAllTransactions(userId: String): List<WorkEntryEntity> {
        return try {
            db?.let { firestore ->
                val snapshot = firestore.collection("users")
                    .document(userId)
                    .collection("transactions")
                    .get()
                    .await()
                snapshot.documents.mapNotNull { it.toObject(WorkEntryEntity::class.java) }
            } ?: emptyList()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    suspend fun saveSettingsToCloud(userId: String, ownerName: String, ownerPhone: String, tractorNumber: String, upiId: String, defaultRate: Double) {
        try {
            db?.let { firestore ->
                val settingsData = mapOf(
                    "ownerName" to ownerName,
                    "ownerPhone" to ownerPhone,
                    "tractorNumber" to tractorNumber,
                    "upiId" to upiId,
                    "defaultRate" to defaultRate,
                    "updatedAt" to System.currentTimeMillis()
                )
                firestore.collection("users")
                    .document(userId)
                    .collection("settings")
                    .document("profile")
                    .set(settingsData, com.google.firebase.firestore.SetOptions.merge())
                    .await()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun fetchSettingsFromCloud(userId: String): Map<String, Any>? {
        return try {
            db?.let { firestore ->
                val doc = firestore.collection("users")
                    .document(userId)
                    .collection("settings")
                    .document("profile")
                    .get()
                    .await()
                doc.data
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun migrateLocalDataToCloud(userId: String, localEntries: List<WorkEntryEntity>) {
        try {
            for (entry in localEntries) {
                uploadTransaction(userId, entry)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
