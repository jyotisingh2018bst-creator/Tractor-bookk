package com.example.data

/** Accept the numeric digits supplied by local Hindi and English keyboards. */
object HisabInput {
    private fun normalize(raw: String): String = raw.trim().map { c ->
        val digit = Character.digit(c,10)
        if (digit >= 0) ('0'.code+digit).toChar() else c
    }.joinToString("")
    fun whole(raw: String, blankIsZero: Boolean = false): Int? {
        val s = normalize(raw)
        if (s.isEmpty()) return if (blankIsZero) 0 else null
        if (!s.all { it in '0'..'9' }) return null
        return s.toIntOrNull()
    }
    fun amount(raw: String, blankIsZero: Boolean = false): Double? {
        val s = normalize(raw)
        if (s.isEmpty()) return if (blankIsZero) 0.0 else null
        if (!s.matches(Regex("(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{2,3})+)(?:\\.[0-9]*)?|\\.[0-9]+"))) return null
        return s.replace(",","").toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
    }
    fun minutes(hours: String, minutes: String): Int? {
        val h = whole(hours,true) ?: return null
        val m = whole(minutes,true) ?: return null
        val total = h.toLong()*60L+m.toLong()
        return total.takeIf { it in 0L..6000000L }?.toInt()
    }
}
