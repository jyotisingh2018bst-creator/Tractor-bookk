package com.example.data

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class FirestoreSyncManager(private val context: Context) {
    private val db: FirebaseFirestore? by lazy {
        try {
            FirebaseFirestore.getInstance()
        } catch (e: Exception) {
            null
        }
    }

    suspend fun uploadEntryToCloud(userKey: String, entry: WorkEntryEntity) {
        try {
            db?.let { firestore ->
                firestore.collection("users")
                    .document(userKey)
                    .collection("entries")
                    .document(entry.id.toString())
                    .set(entry)
                    .await()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun deleteEntryFromCloud(userKey: String, entryId: Long) {
        try {
            db?.let { firestore ->
                firestore.collection("users")
                    .document(userKey)
                    .collection("entries")
                    .document(entryId.toString())
                    .delete()
                    .await()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun fetchCloudEntries(userKey: String): List<WorkEntryEntity> {
        return try {
            db?.let { firestore ->
                val snapshot = firestore.collection("users")
                    .document(userKey)
                    .collection("entries")
                    .get()
                    .await()
                snapshot.documents.mapNotNull { it.toObject(WorkEntryEntity::class.java) }
            } ?: emptyList()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }
}
