package com.example.data

/** Defaults in rupees per hour, except Trolley per unit; a stored per-user override takes precedence. */
object WorkRates {
    val defaults = linkedMapOf(
        "Rotavator" to 1200.0,
        "Cultivator" to 900.0,
        "Harrow" to 1000.0,
        "Trolley" to 800.0,
        "Plough" to 1400.0,
        "Kani" to 900.0,
        "Dhan Thresher" to 1800.0,
        "Gehu Thresher" to 1600.0
    )
    const val CUSTOM = "Custom"
    const val MAX_CUSTOM_NAME = 80
    val types: List<String> get() = defaults.keys.toList() + CUSTOM
    /** Named custom work is stored as the actual work label; it remains hourly. */
    fun selectionFor(storedType: String): String = if(storedType in defaults) storedType else CUSTOM
    fun customNameFor(storedType: String): String =
        if(selectionFor(storedType)==CUSTOM && storedType!=CUSTOM) storedType else ""
    fun validCustomName(raw: String): Boolean {
        val name=raw.trim()
        return name.isNotEmpty() && name.length<=MAX_CUSTOM_NAME && name.none { it.isISOControl() } &&
            !name.equals(CUSTOM,ignoreCase=true) && defaults.keys.none { it.equals(name,ignoreCase=true) }
    }
    /** Allow an unchanged legacy unnamed Custom record to remain editable. */
    fun resolveType(selection: String, customName: String, originalType: String? = null): String? {
        if(selection in defaults) return selection
        if(selection!=CUSTOM) return null
        val name=customName.trim()
        if(validCustomName(name)) return name
        if(originalType!=null && selectionFor(originalType)==CUSTOM &&
            ((originalType==CUSTOM && name.isEmpty()) || (originalType!=CUSTOM && name==originalType))) return originalType
        return null
    }
    fun validNewType(type: String): Boolean = type in defaults || validCustomName(type)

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
