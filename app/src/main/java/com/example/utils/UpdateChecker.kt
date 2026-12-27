package com.example.utils

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

object UpdateChecker {
    private val client = OkHttpClient()
    private const val GITHUB_REPO_API = "https://api.github.com/repos/jyotisingh2018bst-creator/Tractor-bookk/releases/latest"

    suspend fun checkForLatestRelease(context: Context): Pair<String, String>? {
        return withContext(Dispatchers.IO) {
            try {
                val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                val currentVersionName = packageInfo.versionName ?: "1.2"

                val prefs = context.getSharedPreferences("tractor_book_prefs", Context.MODE_PRIVATE)
                val dismissedVersion = prefs.getString("dismissed_update_version", "")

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

                    if (tagName.isNotBlank() && tagName != dismissedVersion) {
                        if (!tagName.contains(currentVersionName, ignoreCase = true)) {
                            Pair(tagName, htmlUrl)
                        } else {
                            null
                        }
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
