package com.example.data

import android.content.Context
import com.example.data.FirestoreSyncManager.Companion.toMap
import org.json.JSONArray
import org.json.JSONObject

/** Account-isolated durable outbox: persist before acknowledging a new ledger entry. */
class PendingHisabStore(context: Context) {
    data class Draft(val entry: WorkEntryEntity, val payments: List<PaymentEvent>)
    private val prefs = context.getSharedPreferences("pending_hisab_v25", Context.MODE_PRIVATE)
    private fun prefix(uid: String) = "$uid:record:"
    private fun key(uid: String, id: Long) = prefix(uid)+id
    fun put(uid: String, draft: Draft): Boolean {
        val data = JSONObject(draft.entry.toMap()).put("payments", JSONArray(draft.payments.map { JSONObject(it.toMap()) }))
        return prefs.edit().putString(key(uid,draft.entry.id),data.toString()).commit()
    }
    fun remove(uid: String,id: Long): Boolean = prefs.edit().remove(key(uid,id)).commit()
    fun load(uid: String): List<Draft> = prefs.all.entries
        .filter { it.key.startsWith(prefix(uid)) && it.value is String }
        .mapNotNull { (_,raw) -> runCatching { decode(JSONObject(raw as String)) }.getOrNull() }
    private fun decode(o: JSONObject): Draft {
        val e = WorkEntryEntity(o.getLong("id"),o.getString("farmerName"),o.optString("village"),o.optString("mobileNumber"),
            o.getString("workType"),o.getLong("date"),o.getInt("durationMinutes"),o.getDouble("ratePerHour"),
            o.getDouble("totalBill"),o.getDouble("paidAmount"),o.optString("paymentMode","Cash"),o.optString("notes"),
            o.getLong("timestamp"),o.optInt("trolleyCount",0),o.optString("fieldPhoto"),o.optString("fieldLocation"),o.optDouble("areaBigha",0.0),o.optLong("deletedAt",0L),o.optString("tractorId"),o.optString("driverId"),o.optString("customerSignature"))
        val a = o.optJSONArray("payments") ?: JSONArray()
        val payments = (0 until a.length()).mapNotNull { i ->
            val p = a.getJSONObject(i)
            PaymentEvent.parse(p.keys().asSequence().associateWith { p.get(it) })
        }
        return Draft(e,payments)
    }
}
