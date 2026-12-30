package com.example.data

import java.util.Locale

object AppLanguages {
    val names = linkedMapOf("en" to "English", "hi" to "हिंदी", "bho" to "भोजपुरी",
        "bn" to "বাংলা", "mr" to "मराठी", "gu" to "ગુજરાતી", "pa" to "ਪੰਜਾਬੀ",
        "ta" to "தமிழ்", "te" to "తెలుగు", "kn" to "ಕನ್ನಡ", "ml" to "മലയാളം", "or" to "ଓଡ଼ିଆ")
    fun key(text: String) = text.trim().lowercase(Locale.ROOT)
    fun parse(lines: Sequence<String>): Map<String,List<String>> = buildMap {
        lines.forEach { line ->
            val parts = line.split('|')
            if (parts.size == names.size) {
                val aliases = parts.first().split('~')
                val values = listOf(aliases.first()) + parts.drop(1)
                aliases.forEach { put(key(it), values) }
            }
        }
    }
    fun translate(dictionary: Map<String,List<String>>, text: String, code: String): String =
        dictionary[key(text)]?.getOrNull(names.keys.indexOf(code))?.takeIf { it.isNotBlank() } ?: text
}
