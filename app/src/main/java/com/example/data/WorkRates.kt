package com.example.data

/** Defaults in rupees per hour; a stored per-user override takes precedence. */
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
    fun isValid(rate: Double): Boolean = rate.isFinite() && rate >= 0
    fun format(rate: Double): String = if (rate == rate.toLong().toDouble()) rate.toLong().toString() else rate.toString()
    fun rate(type: String, overrides: Map<*, *>?, custom: Double): Double {
        val preset = defaults[type] ?: return custom.takeIf(::isValid) ?: 1000.0
        val override = (overrides?.get(type) as? Number)?.toDouble()
        return override?.takeIf(::isValid) ?: preset
    }
}
