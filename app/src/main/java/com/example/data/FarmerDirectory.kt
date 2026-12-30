package com.example.data

/** Existing ledger identity is the trimmed name and village; do not merge same-name
 * farmers from different villages or introduce a new database collection. */
data class FarmerContact(val name: String, val village: String, val mobile: String)

object FarmerDirectory {
    fun contactFor(entries: List<WorkEntryEntity>): FarmerContact? {
        val first = entries.firstOrNull() ?: return null
        val mobile = entries.asSequence()
            .filter { it.mobileNumber.isNotBlank() }
            .maxWithOrNull(compareBy<WorkEntryEntity> { it.timestamp }.thenBy { it.date }.thenBy { it.id })
            ?.mobileNumber?.trim().orEmpty()
        return FarmerContact(first.farmerName.trim(), first.village.trim(), mobile)
    }

    fun fromEntries(entries: List<WorkEntryEntity>): List<FarmerContact> =
        entries.filter { it.farmerName.isNotBlank() }
            .groupBy { it.farmerName.trim() to it.village.trim() }
            .values.mapNotNull(::contactFor)
            .sortedWith(compareBy<FarmerContact> { it.name.lowercase() }.thenBy { it.village.lowercase() })

    fun suggestions(contacts: List<FarmerContact>, query: String, limit: Int = 6): List<FarmerContact> {
        val name = query.trim()
        if (name.isEmpty() || limit <= 0) return emptyList()
        return contacts.asSequence()
            .filter { it.name.contains(name, ignoreCase = true) }
            .sortedWith(compareBy<FarmerContact> {
                when {
                    it.name.equals(name, ignoreCase = true) -> 0
                    it.name.startsWith(name, ignoreCase = true) -> 1
                    else -> 2
                }
            }.thenBy { it.name.lowercase() }.thenBy { it.village.lowercase() })
            .take(limit).toList()
    }
}
