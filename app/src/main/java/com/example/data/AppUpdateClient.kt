package com.example.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class AppUpdateClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(12,TimeUnit.SECONDS).readTimeout(30,TimeUnit.SECONDS)
        .followRedirects(true).followSslRedirects(false).build()

    private fun request(url: String) = Request.Builder().url(url)
        .header("User-Agent","TractorBook-Update/1").header("Cache-Control","no-cache").build()
    private fun checkConnection(response: okhttp3.Response) {
        val url=response.request.url
        require(url.isHttps && AppUpdateInfo.trustedHost(url.host)) { "Untrusted update host." }
    }
    private fun readLimited(input: InputStream, max: Int): ByteArray {
        val out=ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true) {
            val n=input.read(buffer)
            if(n<0) break
            require(out.size()+n<=max) { "Update information is too large." }
            out.write(buffer,0,n)
        }
        return out.toByteArray()
    }
    fun latest(packageName: String): AppUpdateInfo? {
        http.newCall(request(AppUpdateInfo.LATEST_MANIFEST)).execute().use { response ->
            checkConnection(response)
            if(response.code==404) error("No update release has been published yet.")
            check(response.isSuccessful) { "Update server unavailable (${response.code})." }
            val body=response.body ?: error("Missing update information.")
            val json=JSONObject(readLimited(body.byteStream(),64*1024).toString(Charsets.UTF_8))
            require(json.optInt("schema",0)==1) { "Unsupported update information." }
            return AppUpdateInfo.validate(json.getLong("versionCode"),json.getString("versionName"),
                json.getString("packageName"),json.getString("sha256"),json.getLong("sizeBytes"),
                json.optString("notes",""),packageName) ?: error("Invalid update information.")
        }
    }
    suspend fun download(context: Context, info: AppUpdateInfo, onProgress: (Int)->Unit): File {
        val dir=File(context.cacheDir,"verified_updates")
        check(dir.isDirectory || dir.mkdirs()) { "Update folder unavailable." }
        // Always fetch the official asset, never a URL supplied by arbitrary metadata.
        val partial=File(dir,"TractorBook-${info.versionCode}.part")
        val final=File(dir,"TractorBook-${info.versionCode}.apk")
        partial.delete(); final.delete()
        try {
            val digest=MessageDigest.getInstance("SHA-256")
            var total=0L
            http.newCall(request(info.downloadUrl)).execute().use { response ->
                checkConnection(response)
                check(response.isSuccessful) { "APK download failed (${response.code})." }
                val body=response.body ?: error("Empty update download.")
                if(body.contentLength()!=-1L) require(body.contentLength()==info.sizeBytes) { "Unexpected APK size." }
                body.byteStream().use { input ->
                    partial.outputStream().buffered().use { out ->
                        val buffer=ByteArray(64*1024)
                        var previous=-1
                        while(true) {
                            currentCoroutineContext().ensureActive()
                            val n=input.read(buffer)
                            if(n<0) break
                            total+=n
                            require(total<=info.sizeBytes) { "APK larger than expected." }
                            out.write(buffer,0,n); digest.update(buffer,0,n)
                            val percent=((total*100L)/info.sizeBytes).toInt()
                            if(percent!=previous) { previous=percent; onProgress(percent) }
                        }
                    }
                }
            }
            require(total==info.sizeBytes) { "APK download incomplete." }
            require(hex(digest.digest())==info.sha256) { "APK checksum mismatch." }
            check(partial.renameTo(final)) { "Unable to save update." }
            validateApk(context,final,info)
            return final
        } catch(e: Exception) {
            partial.delete(); final.delete(); throw e
        }
    }
    /** Before opening Android Package Installer, enforce app ID, version and
     * current signing certificate. The OS independently verifies the signature. */
    @Suppress("DEPRECATION")
    fun validateApk(context: Context, file: File, info: AppUpdateInfo) {
        require(file.isFile && file.length()==info.sizeBytes) { "APK missing or incomplete." }
        val pm=context.packageManager
        val flags=if(Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val installed=pm.getPackageInfo(context.packageName,flags)
        val candidate=pm.getPackageArchiveInfo(file.absolutePath,flags) ?: error("Invalid APK.")
        require(candidate.packageName==context.packageName && candidate.packageName==info.packageName) { "Different Android package." }
        val code=PackageInfoCompat.getLongVersionCode(candidate)
        require(code==info.versionCode && code>PackageInfoCompat.getLongVersionCode(installed)) { "Unexpected APK version." }
        require(certs(installed).isNotEmpty() && certs(installed)==certs(candidate)) { "APK signing certificate does not match." }
    }
    @Suppress("DEPRECATION")
    private fun certs(info: PackageInfo): Set<String> {
        val signatures=if(Build.VERSION.SDK_INT>=28) info.signingInfo?.apkContentsSigners else info.signatures
        return signatures.orEmpty().map { hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }.toSet()
    }
    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
