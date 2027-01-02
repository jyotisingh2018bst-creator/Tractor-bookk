package com.example.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.FieldValue
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.tasks.await
import java.nio.ByteBuffer
import java.security.MessageDigest

/** Only call after real Firebase Authentication. No email-based database paths. */
class FirestoreSyncManager {
    private val db get() = FirebaseFirestore.getInstance()
    private fun user(uid: String) = db.collection("users").document(uid)
    private fun diesel(uid: String) = user(uid).collection("dieselExpenses")
    private fun records(uid: String) = user(uid).collection("transactions")
    private fun profile(uid: String) = user(uid).collection("settings").document("profile")
    private fun validUser(uid: String) {
        require(FirebaseAuth.getInstance().currentUser?.uid == uid) { "Sign in again" }
    }

    data class Snapshot(val entries: List<WorkEntryEntity>, val histories: Map<Long, List<PaymentEvent>>, val cached: Boolean, val pending: Boolean)
    fun observeEntries(uid: String, accept: (Snapshot) -> Unit, error: (Exception) -> Unit): ListenerRegistration {
        validUser(uid)
        return records(uid).addSnapshotListener(MetadataChanges.INCLUDE) { value, failure ->
            if (failure != null) error(failure)
            else if (value != null) try {
                val list = value.documents.map { it.toEntry() }.sortedWith(compareByDescending<WorkEntryEntity> { it.date }.thenByDescending { it.timestamp })
                val histories = value.documents.associate { doc ->
                    doc.id.toLong() to ((doc.get("payments") as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let { m -> PaymentEvent.parse(m) } } ?: emptyList())
                }
                accept(Snapshot(list, histories, value.metadata.isFromCache, value.metadata.hasPendingWrites()))
            } catch (e: Exception) { error(e) }
        }
    }
    fun observeProfile(uid: String, accept: (Map<String, Any>?, Boolean, Boolean) -> Unit, error: (Exception) -> Unit): ListenerRegistration {
        validUser(uid)
        return profile(uid).addSnapshotListener(MetadataChanges.INCLUDE) { value, failure ->
            if (failure != null) error(failure)
            else if (value != null) accept(value.data, value.metadata.isFromCache, value.metadata.hasPendingWrites())
        }
    }
    fun upload(uid: String, e: WorkEntryEntity, payments: List<PaymentEvent>): Task<Void> { validUser(uid); return records(uid).document(e.id.toString()).set(e.toMap() + ("payments" to payments.map { it.toMap() })) }
    // Unlike an unconditional set, a retry cannot overwrite a record already
    // created on the server (including later payment changes from another phone).
    suspend fun createIfMissing(uid: String, e: WorkEntryEntity, payments: List<PaymentEvent>) {
        validUser(uid)
        val ref = records(uid).document(e.id.toString())
        db.runTransaction { tx ->
            val existing = tx.get(ref)
            if (!existing.exists()) tx.set(ref,e.toMap()+("payments" to payments.map { it.toMap() }))
            null
        }.await()
    }
    fun updateDetails(uid: String, e: WorkEntryEntity): Task<Void> { validUser(uid); return records(uid).document(e.id.toString()).update(e.toMap() - setOf("paidAmount","paymentMode","deletedAt")) }
    fun observeDiesel(uid: String, accept: (List<DieselExpense>,Boolean,Boolean) -> Unit, error: (Exception) -> Unit): ListenerRegistration {
        validUser(uid)
        return diesel(uid).addSnapshotListener(MetadataChanges.INCLUDE) { value, failure ->
            if (failure != null) error(failure)
            else if (value != null) accept(value.documents.mapNotNull { it.data?.let { m -> DieselExpense.parse(m) } }.sortedByDescending { it.date }, value.metadata.isFromCache, value.metadata.hasPendingWrites())
        }
    }
    fun saveDiesel(uid: String, e: DieselExpense): Task<Void> { validUser(uid); return diesel(uid).document(e.id.toString()).set(e.toMap()) }
    fun deleteDiesel(uid: String, id: Long): Task<Void> { validUser(uid); return diesel(uid).document(id.toString()).delete() }
    fun setDeleted(uid: String, id: Long, deletedAt: Long): Task<Void> { validUser(uid); return records(uid).document(id.toString()).update("deletedAt",deletedAt) }
    fun deleteEntries(uid:String,ids:List<Long>):Task<Void> {
        validUser(uid);require(ids.size in 1..400)
        val timestamp=System.currentTimeMillis()
        val batch=db.batch()
        ids.forEach{batch.update(records(uid).document(it.toString()),"deletedAt",timestamp)}
        return batch.commit()
    }
    fun addPayment(uid: String, id: Long, event: PaymentEvent): Task<Void> { validUser(uid); return records(uid).document(id.toString()).update(mapOf("paidAmount" to FieldValue.increment(event.amount), "paymentMode" to event.mode, "payments" to FieldValue.arrayUnion(event.toMap()))) }
    /** Atomically apply a single receipt to every affected work record. Firestore
     * queues an offline batch as one write; no half-saved payment is possible. */
    fun addFarmerPayment(uid: String, allocations: List<FarmerPayments.Allocation>, receiptId: String, mode: String, date: Long): Task<Void> {
        validUser(uid)
        require(allocations.isNotEmpty() && allocations.size <= FarmerPayments.MAX_ALLOCATIONS)
        val batch = db.batch()
        for (a in allocations) {
            val event = PaymentEvent.create(a.paise / 100.0,mode,date,receiptId)
            batch.update(records(uid).document(a.entryId.toString()),mapOf(
                "paidAmount" to FieldValue.increment(event.amount),
                "paymentMode" to event.mode,
                "payments" to FieldValue.arrayUnion(event.toMap())
            ))
        }
        return batch.commit()
    }
    /** Read current server state before replacing a receipt. Transactions retry
     * on concurrent writes, so later payments are never silently overwritten. */
    suspend fun correctPayment(uid: String, receipt: FarmerPayments.Receipt, receivedPaise: Long,
        mode: String, date: Long, candidateIds: Set<Long>, revision: String, deleting:Boolean=false) {
        validUser(uid)
        val ids = (receipt.parts.map { it.entryId } + candidateIds).distinct()
        require(ids.isNotEmpty())
        db.runTransaction { tx ->
            val snapshots = ids.map { id -> id to tx.get(records(uid).document(id.toString())) }
                .filter { it.second.exists() }
            val entries = snapshots.map { (_,doc) -> doc.toEntry() }.filter { it.deletedAt==0L }
            val originals = snapshots.associate { (id,doc) ->
                val raw = doc.get("payments")
                val maps = if (raw == null) emptyList() else (raw as? List<*>)?.map {
                    @Suppress("UNCHECKED_CAST")
                    (it as? Map<String,Any>) ?: error("Invalid payment history")
                } ?: error("Invalid payment history")
                id to maps
            }
            val histories = originals.mapValues { (_,maps) -> maps.map { PaymentEvent.parse(it) ?: error("Invalid payment history") } }
            val changes = PaymentCorrections.plan(entries,histories,receipt,receivedPaise,mode,date,revision,deleting)
                ?: error("Payment changed or amount is invalid. Reopen the payment and retry.")
            for(change in changes) {
                val previous = originals[change.entryId].orEmpty().associateBy { it["id"] }
                // Preserve any additional metadata on unrelated history events.
                val maps = change.payments.map { event ->
                    val old = previous[event.id]
                    if (old != null && PaymentEvent.parse(old)==event) old
                    else (old.orEmpty() - setOf("receiptId","revision")) + event.toMap()
                }
                tx.update(records(uid).document(change.entryId.toString()),mapOf(
                    "paidAmount" to change.paidPaise/100.0,"paymentMode" to change.mode,"payments" to maps
                ))
            }
            null
        }.await()
    }
    fun saveProfile(uid: String, data: Map<String, Any>): Task<Void> { validUser(uid); return profile(uid).set(data, SetOptions.merge()) }
    suspend fun verifySync(uid: String) {
        validUser(uid)
        db.waitForPendingWrites().await()
        records(uid).get(Source.SERVER).await()
        profile(uid).get(Source.SERVER).await()
        diesel(uid).get(Source.SERVER).await()
    }
    suspend fun importMissing(uid: String, entries: List<WorkEntryEntity>, legacyProfile: Map<String, Any>?, histories: Map<Long,List<PaymentEvent>> = emptyMap(), expenses: List<DieselExpense> = emptyList()) {
        validUser(uid)
        // Transactions avoid overwriting already uploaded IDs even when another phone is importing.
        for (chunk in entries.chunked(20)) {
            validUser(uid)
            db.runTransaction { t ->
                val pairs = chunk.map { e -> records(uid).document(e.id.toString()) to e }
                val absent = pairs.map { (ref, e) -> Triple(ref, e, !t.get(ref).exists()) }
                absent.filter { it.third }.forEach { t.set(it.first, it.second.toMap() + ("payments" to histories[it.second.id].orEmpty().map { event -> event.toMap() })) }
                null
            }.await()
        }
        if (legacyProfile != null) db.runTransaction { t ->
            val ref = profile(uid)
            if (!t.get(ref).exists()) t.set(ref, legacyProfile)
            null
        }.await()
        for (chunk in expenses.chunked(100)) {
            validUser(uid)
            db.runTransaction { t ->
                val pairs = chunk.map { e -> diesel(uid).document(e.id.toString()) to e }
                val absent = pairs.filter { !t.get(it.first).exists() }
                absent.forEach { t.set(it.first, it.second.toMap()) }
                null
            }.await()
        }
        verifySync(uid)
    }

    private fun DocumentSnapshot.toEntry() = WorkEntryEntity(
        id = id.toLongOrNull() ?: error("Invalid transaction ID"),
        farmerName = getString("farmerName") ?: error("Missing farmer name"),
        village = getString("village") ?: "",
        mobileNumber = getString("mobileNumber") ?: "",
        workType = getString("workType") ?: "",
        date = getLong("date") ?: 0,
        durationMinutes = (getLong("durationMinutes") ?: 0).toInt(),
        ratePerHour = getDouble("ratePerHour") ?: 0.0,
        totalBill = getDouble("totalBill") ?: 0.0,
        paidAmount = getDouble("paidAmount") ?: 0.0,
        paymentMode = getString("paymentMode") ?: "Cash",
        notes = getString("notes") ?: "",
        timestamp = getLong("timestamp") ?: 0,
        trolleyCount = (getLong("trolleyCount") ?: 0).toInt(),
        fieldPhoto = getString("fieldPhoto") ?: "",
        fieldLocation = getString("fieldLocation") ?: "",
        areaBigha = getDouble("areaBigha") ?: 0.0,
        deletedAt = getLong("deletedAt") ?: 0L,
        tractorId = getString("tractorId") ?: "", driverId = getString("driverId") ?: "", customerSignature = getString("customerSignature") ?: ""
    )
    companion object {
        fun WorkEntryEntity.toMap(): Map<String, Any> = mapOf(
            "id" to id, "farmerName" to farmerName, "village" to village, "mobileNumber" to mobileNumber,
            "workType" to workType, "date" to date, "durationMinutes" to durationMinutes,
            "ratePerHour" to ratePerHour, "totalBill" to totalBill, "paidAmount" to paidAmount,
            "paymentMode" to paymentMode, "notes" to notes, "timestamp" to timestamp, "trolleyCount" to trolleyCount,
            "fieldPhoto" to fieldPhoto, "fieldLocation" to fieldLocation, "areaBigha" to areaBigha, "deletedAt" to deletedAt, "tractorId" to tractorId, "driverId" to driverId, "customerSignature" to customerSignature
        )
        fun deterministicId(input: String): Long = (ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(input.toByteArray())).long and Long.MAX_VALUE).coerceAtLeast(1L)
    }
}
