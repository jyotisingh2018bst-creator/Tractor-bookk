package com.example.data

object PhoneNumbers {
    fun digits(raw:String) = raw.mapNotNull { it.digitToIntOrNull()?.toString() }.joinToString("")
    // India is the default; an explicitly entered international prefix is retained.
    fun display(raw:String):String {
        val d=digits(raw)
        return when {
            raw.trimStart().startsWith("+") -> "+$d"
            d.isEmpty() -> "+91"
            d.length==12 && d.startsWith("91") -> "+$d"
            else -> "+91$d"
        }
    }
    fun saved(raw:String):String = display(raw).let { if(it=="+" || it=="+91") "" else it }
    fun whatsapp(raw:String):String? {
        val s=saved(raw).removePrefix("+")
        return s.takeIf { it.length in 8..15 && !it.startsWith("0") && (!it.startsWith("91") || it.length==12) }
    }
}
