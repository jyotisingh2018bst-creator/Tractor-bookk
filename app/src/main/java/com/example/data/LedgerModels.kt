package com.example.data

import java.util.UUID

data class PaymentEvent(val id: String, val amount: Double, val mode: String, val date: Long) {
    fun toMap(): Map<String, Any> = mapOf("id" to id, "amount" to amount, "mode" to mode, "date" to date)
    companion object {
        fun create(amount: Double, mode: String, date: Long) = PaymentEvent(UUID.randomUUID().toString(), amount, mode, date)
        fun parse(data: Map<*, *>): PaymentEvent? {
            val id = data["id"] as? String ?: return null
            val amount = (data["amount"] as? Number)?.toDouble() ?: return null
            val mode = data["mode"] as? String ?: return null
            val date = (data["date"] as? Number)?.toLong() ?: return null
            return if (id.isNotBlank() && amount.isFinite() && amount > 0 && mode in listOf("Cash","UPI") && date > 0) PaymentEvent(id, amount, mode, date) else null
        }
    }
}
data class DieselExpense(val id: Long, val date: Long, val amount: Double, val liters: Double, val note: String) {
    fun toMap(): Map<String, Any> = mapOf("id" to id, "date" to date, "amount" to amount, "liters" to liters, "note" to note)
    fun valid() = id > 0 && date > 0 && amount.isFinite() && amount > 0 && liters.isFinite() && liters >= 0
    companion object {
        fun parse(m: Map<*, *>): DieselExpense? {
            val e = DieselExpense((m["id"] as? Number)?.toLong() ?: return null, (m["date"] as? Number)?.toLong() ?: return null, (m["amount"] as? Number)?.toDouble() ?: return null, (m["liters"] as? Number)?.toDouble() ?: 0.0, m["note"] as? String ?: "")
            return e.takeIf { it.valid() }
        }
    }
}
