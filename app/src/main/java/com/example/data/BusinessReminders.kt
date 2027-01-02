package com.example.data
import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import org.json.JSONObject

object BusinessReminders {
    private const val CHANNEL="tractor_business"
    private fun prefs(c:Context)=c.getSharedPreferences("business_reminders",Context.MODE_PRIVATE)
    private fun pending(c:Context,id:String)=PendingIntent.getBroadcast(c,0,Intent(c,BusinessAlarmReceiver::class.java).setData(Uri.parse("tractorbook://reminder/$id")),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun stored(c:Context):Map<String,Long> = runCatching{
        val o=JSONObject(prefs(c).getString("alarms","{}")?:"{}");o.keys().asSequence().associateWith{o.getLong(it)}
    }.getOrDefault(emptyMap())
    fun clear(c:Context){
        val a=c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        stored(c).keys.forEach{a.cancel(pending(c,it))}
        prefs(c).edit().remove("alarms").remove("uid").apply()
    }
    fun sync(c:Context,uid:String,records:List<BusinessRecord>){
        val now=System.currentTimeMillis()
        val next=records.filter{it.kind in setOf("booking","service","reminder")&&!it.closed&&!it.archived&&it.date>now}.associate{it.id to it.date}
        if(prefs(c).getString("uid","")==uid && next==stored(c))return
        clear(c);prefs(c).edit().putString("uid",uid).putString("alarms",JSONObject(next).toString()).apply()
        rearm(c)
    }
    fun rearm(c:Context){
        val a=c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        stored(c).filterValues{it>System.currentTimeMillis()}.forEach{(id,time)->runCatching{a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,time,pending(c,id))}}
    }
    fun notify(c:Context,id:String){
        if(id !in stored(c))return
        if(Build.VERSION.SDK_INT>=33 && ContextCompat.checkSelfPermission(c,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
        val n=c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if(Build.VERSION.SDK_INT>=26)n.createNotificationChannel(NotificationChannel(CHANNEL,"Tractor Book reminders",NotificationManager.IMPORTANCE_DEFAULT))
        val launch=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        n.notify(id,1,NotificationCompat.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Tractor Book")
            .setContentText("आपका बुकिंग, सर्विस या भुगतान रिमाइंडर है। ऐप खोलें।").setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(launch).build())
    }
}
class BusinessAlarmReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){intent.data?.lastPathSegment?.let{BusinessReminders.notify(context,it)}}
}
class BusinessBootReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){if(intent.action==Intent.ACTION_BOOT_COMPLETED||intent.action==Intent.ACTION_MY_PACKAGE_REPLACED)BusinessReminders.rearm(context)}
}
