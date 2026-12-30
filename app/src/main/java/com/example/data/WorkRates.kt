package com.example.data

/** Defaults in rupees per hour, except Trolley per unit; a stored per-user override takes precedence. */
object WorkRates {
    val defaults = linkedMapOf(
        "Rotavator" to 1200.0,
        "Cultivator" to 900.0,
        "Harrow" to 1000.0,
        "Trolley" to 800.0,
        "Plough" to 1400.0,
        "Dhan Thresher" to 1800.0,
        "Gehu Thresher" to 1600.0
    )
    val types: List<String> get() = defaults.keys.toList() + "Custom"
    const val MAX_TROLLEY_COUNT = 100000
    fun isTrolley(type: String): Boolean = type == "Trolley"
    fun unit(type: String): String = if (isTrolley(type)) "trolley" else "hr"
    fun validCount(count: Int): Boolean = count in 1..MAX_TROLLEY_COUNT
    fun bill(minutes: Int, rate: Double, trolleyCount: Int = 0): Double =
        kotlin.math.round((if (trolleyCount > 0) trolleyCount * rate else minutes / 60.0 * rate) * 100.0) / 100.0
    fun isValid(rate: Double): Boolean = rate.isFinite() && rate >= 0
    fun format(rate: Double): String = if (rate == rate.toLong().toDouble()) rate.toLong().toString() else rate.toString()
    fun rate(type: String, overrides: Map<*, *>?, custom: Double): Double {
        val preset = defaults[type] ?: return custom.takeIf(::isValid) ?: 1000.0
        val override = (overrides?.get(type) as? Number)?.toDouble()
        return override?.takeIf(::isValid) ?: preset
    }
}
