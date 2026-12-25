package com.example.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

object UpdateChecker {
    private val client = OkHttpClient()
    private const val GITHUB_REPO_API = "https://api.github.com/repos/jyotisingh2018bst-creator/Tractor-bookk/releases/latest"

    suspend fun checkForLatestRelease(): Pair<String, String>? {
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(GITHUB_REPO_API)
                    .header("Accept", "application/vnd.github.v3+json")
                    .build()
                val response = client.newCall(request).execute()
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext null
                    val json = JSONObject(body)
                    val tagName = json.optString("tag_name", "")
                    val htmlUrl = json.optString("html_url", "https://github.com/jyotisingh2018bst-creator/Tractor-bookk/releases")
                    if (tagName.isNotBlank()) {
                        Pair(tagName, htmlUrl)
                    } else {
                        null
                    }
                } else {
                    null
                }
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }
}
