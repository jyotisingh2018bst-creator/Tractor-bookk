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
    const val OLD_DUE = "Purana Bakaya"
    fun isOldDue(type: String) = type == OLD_DUE
    const val MAX_CUSTOM_NAME = 80
    val types: List<String> get() = defaults.keys.toList() + CUSTOM
    val entryTypes: List<String> get() = defaults.keys.toList() + OLD_DUE + CUSTOM
    /** Named custom work is stored as the actual work label; it remains hourly. */
    fun selectionFor(storedType: String): String = if(storedType in defaults || isOldDue(storedType)) storedType else CUSTOM
    fun customNameFor(storedType: String): String =
        if(selectionFor(storedType)==CUSTOM && storedType!=CUSTOM) storedType else ""
    fun validCustomName(raw: String): Boolean {
        val name=raw.trim()
        return name.isNotEmpty() && name.length<=MAX_CUSTOM_NAME && name.none { it.isISOControl() } &&
            !name.equals(CUSTOM,ignoreCase=true) && !name.equals(OLD_DUE,ignoreCase=true) && name!="पुराना बकाया" && defaults.keys.none { it.equals(name,ignoreCase=true) }
    }
    /** Allow an unchanged legacy unnamed Custom record to remain editable. */
    fun resolveType(selection: String, customName: String, originalType: String? = null): String? {
        if(selection in defaults || isOldDue(selection)) return selection
        if(selection!=CUSTOM) return null
        val name=customName.trim()
        if(validCustomName(name)) return name
        if(originalType!=null && selectionFor(originalType)==CUSTOM &&
            ((originalType==CUSTOM && name.isEmpty()) || (originalType!=CUSTOM && name==originalType))) return originalType
        return null
    }
    fun validNewType(type: String): Boolean = type in defaults || isOldDue(type) || validCustomName(type)

    const val MAX_TROLLEY_COUNT = 100000
    fun isTrolley(type: String): Boolean = type == "Trolley"
    fun unit(type: String): String = if (isTrolley(type)) "trolley" else "hr"
    fun validCount(count: Int): Boolean = count in 1..MAX_TROLLEY_COUNT
    fun validArea(area: Double): Boolean = area.isFinite() && area>0.0 && area<=100000.0
    fun unit(type: String, bighaMode: Boolean): String = if(isTrolley(type)) "trolley" else if(bighaMode) "bigha" else "hr"
    fun bill(minutes: Int, rate: Double, trolleyCount: Int = 0, areaBigha: Double = 0.0): Double =
        kotlin.math.round((when { trolleyCount>0 -> trolleyCount*rate; areaBigha>0 -> areaBigha*rate; else -> minutes/60.0*rate })*100.0)/100.0
    fun entryBill(type: String,minutes: Int,rate: Double,count: Int=0,area: Double=0.0): Double =
        if(isOldDue(type)) FarmerPayments.paise(rate)?.takeIf { it>0 }?.div(100.0) ?: Double.NaN
        else bill(minutes,rate,count,area)
    fun validQuantity(type: String,minutes: Int,count: Int,area: Double,allowLegacy: Boolean = false): Boolean = when {
        !area.isFinite() || area<0 || count<0 || minutes<0 -> false
        isOldDue(type) -> minutes==0 && count==0 && area==0.0
        area>0 -> !isTrolley(type) && validArea(area) && count==0 && minutes==0
        count>0 -> isTrolley(type) && validCount(count) && minutes==0
        isTrolley(type) -> allowLegacy
        else -> minutes>0 || allowLegacy
    }
    fun isValid(rate: Double): Boolean = rate.isFinite() && rate >= 0
    fun format(rate: Double): String = if (rate == rate.toLong().toDouble()) rate.toLong().toString() else rate.toString()
    fun rate(type: String, overrides: Map<*, *>?, custom: Double): Double {
        val preset = defaults[type] ?: return custom.takeIf(::isValid) ?: 1000.0
        val override = (overrides?.get(type) as? Number)?.toDouble()
        return override?.takeIf(::isValid) ?: preset
    }
}
