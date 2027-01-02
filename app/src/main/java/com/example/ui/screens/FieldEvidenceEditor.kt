package com.example.ui.screens

import com.example.ui.L
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.FieldEvidence
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.coroutines.resume

private const val MAX_JPEG_BYTES = 118_000

private fun compressFieldPhoto(bitmap: Bitmap): String {
    var image = bitmap
    fun resize(limit: Int) {
        val longest = maxOf(image.width,image.height)
        if (longest > limit) {
            val scale = limit.toFloat()/longest
            image = Bitmap.createScaledBitmap(image,(image.width*scale).toInt().coerceAtLeast(1),(image.height*scale).toInt().coerceAtLeast(1),true)
        }
    }
    resize(1000)
    for (size in listOf(1000,800,600,400,240)) {
        resize(size)
        for (quality in listOf(85,70,55,40,25)) {
            val output = ByteArrayOutputStream()
            check(image.compress(Bitmap.CompressFormat.JPEG,quality,output))
            if (output.size() <= MAX_JPEG_BYTES) return Base64.encodeToString(output.toByteArray(),Base64.NO_WRAP)
        }
    }
    error("Photo too large")
}

private fun readFieldPhoto(context: Context, uri: Uri): String {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds=true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,bounds) }
    require(bounds.outWidth>0 && bounds.outHeight>0) { "Invalid photo" }
    var sample=1
    while (maxOf(bounds.outWidth,bounds.outHeight)/sample>1800) sample*=2
    val original=resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply { inSampleSize=sample })
    } ?: error("Photo could not be read")
    val orientation=runCatching {
        resolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL) }
    }.getOrNull()
    val degrees=when(orientation) {
        ExifInterface.ORIENTATION_ROTATE_90,ExifInterface.ORIENTATION_TRANSPOSE -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270,ExifInterface.ORIENTATION_TRANSVERSE -> 270f
        else -> 0f
    }
    val flipped=orientation in listOf(ExifInterface.ORIENTATION_FLIP_HORIZONTAL,ExifInterface.ORIENTATION_TRANSPOSE,ExifInterface.ORIENTATION_TRANSVERSE,ExifInterface.ORIENTATION_FLIP_VERTICAL)
    val photo=if (degrees != 0f || flipped) Bitmap.createBitmap(original,0,0,original.width,original.height,Matrix().apply {
        if (flipped) { if (orientation==ExifInterface.ORIENTATION_FLIP_VERTICAL) postScale(1f,-1f) else postScale(-1f,1f) }
        postRotate(degrees)
    },true) else original
    return compressFieldPhoto(photo)
}

private fun Context.hasLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
internal suspend fun capturePosition(context: Context): FieldEvidence.Position = withContext(Dispatchers.Main) {
    check(context.hasLocationPermission()) { "लोकेशन permission दें।" }
    val manager=context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val fine=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
    val providers=listOfNotNull(
        LocationManager.GPS_PROVIDER.takeIf { fine && manager.isProviderEnabled(it) },
        LocationManager.NETWORK_PROVIDER.takeIf { manager.isProviderEnabled(it) }
    )
    check(providers.isNotEmpty()) { "फोन की Location/GPS चालू करें।" }
    val fix = withTimeoutOrNull(25000L) {
        suspendCancellableCoroutine<Location?> { continuation ->
            val listener=object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    val age=SystemClock.elapsedRealtimeNanos()-location.elapsedRealtimeNanos
                    if (age in 0L..120_000_000_000L && location.hasAccuracy() && continuation.isActive) {
                        manager.removeUpdates(this)
                        continuation.resume(location)
                    }
                }
                override fun onProviderEnabled(provider:String) {}
                override fun onProviderDisabled(provider:String) {}
                @Deprecated("Legacy location callback")
                override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?) {}
            }
            continuation.invokeOnCancellation { runCatching { manager.removeUpdates(listener) } }
            var registered=false
            for (provider in providers) {
                if (runCatching { manager.requestLocationUpdates(provider,1000L,0f,listener,Looper.getMainLooper()) }.isSuccess) registered=true
            }
            if (!registered && continuation.isActive) continuation.resume(null)
        }
    } ?: error("लोकेशन नहीं मिली। खुले स्थान में GPS चालू करके फिर कोशिश करें।")
    FieldEvidence.Position(fix.latitude,fix.longitude,fix.accuracy,System.currentTimeMillis()).also { check(it.valid()) }
}

@Composable
private fun EvidencePhoto(photo: String, modifier: Modifier = Modifier) {
    val bitmap=remember(photo) { runCatching {
        if(photo.length>FieldEvidence.MAX_PHOTO_CHARS) null else {
            val data=Base64.decode(photo,Base64.DEFAULT)
            BitmapFactory.decodeByteArray(data,0,data.size)?.asImageBitmap()
        }
    }.getOrNull() }
    if (bitmap!=null) Image(bitmap,contentDescription="खेत की फोटो",modifier=modifier.fillMaxWidth().heightIn(max=230.dp),contentScale=ContentScale.Fit)
    else Text("फोटो पढ़ी नहीं जा सकी।",color=MaterialTheme.colorScheme.error)
}

private fun positionLabel(position: FieldEvidence.Position): String =
    String.format(Locale.US,"%.5f, %.5f • ±%.0f m",position.lat,position.lng,position.accuracy)

// The launchers and their results stay alive above the PIN/fingerprint screen.
// Returning from the external camera/gallery must not discard the draft or bypass the lock.
class FieldPhotoPicker {
    var target by mutableStateOf<String?>(null)
    var result by mutableStateOf<PhotoResult?>(null)
    lateinit var openGallery: (String)->Unit
    lateinit var openCamera: (String)->Unit
    data class PhotoResult(val target: String, val photo: String?, val message: String)
}
val LocalFieldPhotoPicker = staticCompositionLocalOf<FieldPhotoPicker> { error("Photo picker unavailable") }

@Composable
fun rememberFieldPhotoPicker(): FieldPhotoPicker {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val picker=remember { FieldPhotoPicker() }
    var requested by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    fun finish(uri: Uri?, file: File? = null) {
        val token=requested
        if(token==null) { file?.delete(); return }
        if(uri==null) {
            file?.delete()
            picker.result=FieldPhotoPicker.PhotoResult(token,null,"")
            requested=null; picker.target=null; cameraPath=null
            return
        }
        scope.launch {
            try {
                val photo=withContext(Dispatchers.IO) { readFieldPhoto(context,uri) }
                check(FieldEvidence.valid(photo,"") && photo.isNotEmpty())
                picker.result=FieldPhotoPicker.PhotoResult(token,photo,"फोटो जुड़ गई। हिसाब Save करें।")
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) {
                picker.result=FieldPhotoPicker.PhotoResult(token,null,"फोटो नहीं जुड़ी। दूसरी फोटो चुनें।")
            } finally {
                file?.delete(); requested=null; picker.target=null; cameraPath=null
            }
        }
    }
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> finish(uri) }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file=cameraPath?.let { File(it) }
        val uri=if(success && file!=null && file.exists()) Uri.fromFile(file) else null
        finish(uri,file)
    }
    SideEffect {
        picker.target=requested
        picker.openGallery={ token ->
            if(requested==null) {
                requested=token; picker.target=token; picker.result=null
                try { gallery.launch("image/*") }
                catch(e: Exception) { requested=null; picker.target=null; picker.result=FieldPhotoPicker.PhotoResult(token,null,"Gallery नहीं खुली।") }
            }
        }
        picker.openCamera={ token ->
            if(requested==null) {
                requested=token; picker.target=token; picker.result=null
                try {
                    val file=File.createTempFile("field_",".jpg",context.cacheDir)
                    cameraPath=file.absolutePath
                    camera.launch(FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",file))
                } catch(e: Exception) {
                    cameraPath?.let { File(it).delete() }; cameraPath=null; requested=null; picker.target=null
                    picker.result=FieldPhotoPicker.PhotoResult(token,null,"Camera उपलब्ध नहीं है। Gallery से फोटो चुनें।")
                }
            }
        }
    }
    return picker
}

@Composable
fun FieldEvidenceEditor(photo: String, location: String, onPhoto: (String)->Unit, onLocation: (String)->Unit, onBusy: (Boolean)->Unit, token: String) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val picker=LocalFieldPhotoPicker.current
    var locating by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val result=picker.result?.takeIf { it.target==token }
    val busy=locating || picker.target==token || result!=null
    LaunchedEffect(busy) { onBusy(busy) }
    LaunchedEffect(result) {
        if(result!=null) {
            result.photo?.let(onPhoto)
            message=result.message
            picker.result=null
        }
    }
    fun findLocation() {
        if(busy) return
        locating=true; onBusy(true); message="GPS लोकेशन खोज रहे हैं…"
        scope.launch {
            try { onLocation(capturePosition(context).encode()); message="" }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { message=e.message ?: "लोकेशन नहीं मिली।" }
            finally { locating=false; onBusy(false) }
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if(context.hasLocationPermission()) findLocation() else message="लोकेशन permission नहीं मिली। बिना लोकेशन भी हिसाब save कर सकते हैं।"
    }
    val position=remember(location) { FieldEvidence.Position.parse(location) }
    HorizontalDivider()
    Text(L("खेत की फोटो और लोकेशन"),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleSmall)
    Text("Optional • इसी हिसाब के साथ Cloud में सुरक्षित",style=MaterialTheme.typography.bodySmall)
    if(photo.isNotEmpty()) {
        EvidencePhoto(photo)
        TextButton(onClick={onPhoto("")},enabled=!busy) { Text(L("फोटो हटाएँ")) }
    }
    OutlinedButton(onClick={
        onBusy(true); message=""; picker.openCamera(token)
    },modifier=Modifier.fillMaxWidth(),enabled=!busy) {
        Icon(Icons.Default.CameraAlt,null,Modifier.size(18.dp)); Spacer(Modifier.width(8.dp));Text(if(photo.isEmpty()) "कैमरे से फोटो लें" else "नई फोटो लें")
    }
    OutlinedButton(onClick={
        onBusy(true); message=""; picker.openGallery(token)
    },modifier=Modifier.fillMaxWidth(),enabled=!busy) {
        Icon(Icons.Default.Photo,null,Modifier.size(18.dp)); Spacer(Modifier.width(8.dp));Text(L("Gallery से चुनें"))
    }
    if(position!=null) {
        Text("GPS: ${positionLabel(position)}",style=MaterialTheme.typography.bodySmall)
        TextButton(onClick={onLocation("")},enabled=!busy) { Text(L("लोकेशन हटाएँ")) }
    }
    OutlinedButton(onClick={
        if(context.hasLocationPermission()) findLocation()
        else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
    },modifier=Modifier.fillMaxWidth(),enabled=!busy) {
        Icon(Icons.Default.LocationOn,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(if(position==null) "वर्तमान GPS लोकेशन जोड़ें" else "नई GPS लोकेशन लें")
    }
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(message.isNotBlank()) Text(message,style=MaterialTheme.typography.bodySmall)
    HorizontalDivider()
}

@Composable
fun FieldEvidenceSummary(photo: String, location: String) {
    val context=LocalContext.current
    val position=remember(location) { FieldEvidence.Position.parse(location) }
    var showPhoto by remember { mutableStateOf(false) }
    var mapError by remember { mutableStateOf(false) }
    if(photo.isEmpty() && position==null) return
    Column(Modifier.fillMaxWidth().padding(top=8.dp)) {
        if(photo.isNotEmpty()) TextButton(onClick={showPhoto=true}) {
            Icon(Icons.Default.Photo,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(L("खेत की फोटो देखें"))
        }
        if(position!=null) {
            Text("GPS: ${positionLabel(position)}",style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={
                val q="${position.lat},${position.lng}"
                val opened=runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("geo:$q?q=$q"))) }.isSuccess
                if(!opened) mapError=runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://maps.google.com/?q=$q"))) }.isFailure
            }) { Icon(Icons.Default.LocationOn,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(L("Maps में खेत देखें")) }
        }
        if(mapError) Text("Maps उपलब्ध नहीं है।",style=MaterialTheme.typography.bodySmall)
    }
    if(showPhoto) AlertDialog(onDismissRequest={showPhoto=false},title={Text(L("खेत की फोटो"))},text={EvidencePhoto(photo)},confirmButton={TextButton(onClick={showPhoto=false}){Text(L("बंद करें"))}})
}
