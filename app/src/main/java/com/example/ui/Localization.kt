package com.example.ui

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.data.AppLanguages

val LocalAppLanguage = compositionLocalOf { "hi" }

private object AppLexicon {
    @Volatile private var dictionary: Map<String,List<String>>? = null
    @Synchronized private fun load(context: Context): Map<String,List<String>> {
        dictionary?.let { return it }
        return runCatching { context.assets.open("tractor_translations.txt").bufferedReader().use { AppLanguages.parse(it.lineSequence()) } }
            .getOrDefault(emptyMap()).also { dictionary = it }
    }
    fun translate(context: Context, text: String, language: String): String =
        AppLanguages.translate(dictionary ?: load(context), text, language)
}
@Composable fun L(source: String): String {
    val language = LocalAppLanguage.current
    val context = LocalContext.current
    return remember(source, language, context) { AppLexicon.translate(context,source,language) }
}
