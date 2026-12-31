package com.example.data

import android.content.Context
import android.util.AtomicFile
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.json.JSONObject
import java.io.File

/** Firebase client configuration only (never a service-account key or password). */
object CloudConfig {
    private fun configFile(context: Context) = File(context.noBackupFilesDir, "firebase-client.json")

    data class Config(val options: FirebaseOptions, val webClientId: String)
    private fun parse(context: Context, raw: String): Config {
        val root = JSONObject(raw)
        val project = root.getJSONObject("project_info")
        val clients = root.getJSONArray("client")
        val client = (0 until clients.length()).map { clients.getJSONObject(it) }.firstOrNull {
            it.optJSONObject("client_info")?.optJSONObject("android_client_info")?.optString("package_name") == context.packageName
        } ?: error("Firebase Android app must use package: ${context.packageName}")
        val ids = client.optJSONArray("oauth_client")
        val webId = ids?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optInt("client_type") == 3 }?.optString("client_id") }
          ?: client.optJSONObject("services")?.optJSONObject("appinvite_service")?.optJSONArray("other_platform_oauth_client")
              ?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optInt("client_type") == 3 }?.optString("client_id") }
        require(!webId.isNullOrBlank() && webId.endsWith(".apps.googleusercontent.com")) { "Enable Google Sign-In and download a fresh google-services.json from Firebase." }
        val opts = FirebaseOptions.Builder()
            .setApplicationId(client.getJSONObject("client_info").getString("mobilesdk_app_id"))
            .setProjectId(project.getString("project_id"))
            .setApiKey(client.getJSONArray("api_key").getJSONObject(0).getString("current_key"))
            .setGcmSenderId(project.getString("project_number"))
            .build()
        return Config(opts, webId)
    }
    fun read(context: Context): Config? {
        val raw = if (configFile(context).exists()) configFile(context).readText()
                  else runCatching { context.assets.open("google-services.json").bufferedReader().use { it.readText() } }.getOrNull()
        return raw?.let {
            val parsed=parse(context,it)
            // Preserve the client config from the bundled APK before installing
            // subsequent update-channel APKs that may not bundle it.
            if(!configFile(context).exists()) runCatching { persist(context,it) }
            parsed
        }
    }
    private fun persist(context: Context, raw: String) {
        val file=AtomicFile(configFile(context))
        val output=file.startWrite()
        try {
            output.write(raw.toByteArray(Charsets.UTF_8))
            file.finishWrite(output)
        } catch(e:Exception) { file.failWrite(output); throw e }
    }
    fun prepareForUpdate(context: Context): Boolean = runCatching {
        val config=read(context)
        config==null || configFile(context).exists()
    }.getOrDefault(false)
    fun import(context: Context, raw: String): Config {
        require(raw.length <= 200_000) { "Invalid configuration size." }
        val config = parse(context, raw)
        val old = read(context)
        require(old == null || old.options.projectId == config.options.projectId) { "Changing project could hide existing records. Back up first." }
        persist(context,raw)
        return config
    }
    fun initialize(context: Context, config: Config) {
        if (FirebaseApp.getApps(context).none { it.name == FirebaseApp.DEFAULT_APP_NAME }) {
            FirebaseApp.initializeApp(context, config.options)
        }
    }
}
