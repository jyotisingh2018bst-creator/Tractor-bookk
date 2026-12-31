package com.example.data

import java.math.BigDecimal
import java.net.URLEncoder

/** A payment request, never a payment confirmation. Use the same net dues as farmer payments. */
object UpiBill {
    fun validId(id:String)=id.trim().matches(Regex("[A-Za-z0-9._-]{1,100}@[A-Za-z0-9.-]{1,100}"))
    private fun encode(s:String)=URLEncoder.encode(s,"UTF-8").replace("+","%20")
    fun amount(paise:Long)=BigDecimal.valueOf(paise,2).toPlainString()
    fun uri(upiId:String,owner:String,duePaise:Long):String? {
        if(!validId(upiId) || duePaise<=0) return null
        val payee=owner.trim().ifBlank { "Tractor Book" }.take(80)
        return "upi://pay?pa=${encode(upiId.trim())}&pn=${encode(payee)}&am=${amount(duePaise)}&cu=INR&tn=${encode("Tractor Book outstanding bill")}"
    }
}
