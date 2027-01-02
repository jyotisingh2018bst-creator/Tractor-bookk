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
    const val OPEN_ACTION="com.example.OPEN_BUSINESS_REMINDER"
    private fun prefs(c:Context)=c.getSharedPreferences("business_reminders",Context.MODE_PRIVATE)
    private fun alarms(c:Context)=c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private fun notifications(c:Context)=c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private fun pending(c:Context,id:String)=PendingIntent.getBroadcast(c,0,Intent(c,BusinessAlarmReceiver::class.java).setData(Uri.parse("tractorbook://reminder/$id")),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun stored(c:Context):Map<String,Long> = runCatching{
        val o=JSONObject(prefs(c).getString("alarms","{}")?:"{}");o.keys().asSequence().associateWith{o.getLong(it)}
    }.getOrDefault(emptyMap())
    private fun deliveredKey(c:Context,id:String)="sent:"+prefs(c).getString("uid","")+":"+id
    private fun delivered(c:Context,id:String,date:Long)=prefs(c).getLong(deliveredKey(c,id),0L)==date
    fun clear(c:Context){
        stored(c).keys.forEach{alarms(c).cancel(pending(c,it));notifications(c).cancel(it,1)}
        prefs(c).edit().remove("alarms").remove("uid").apply()
    }
    fun sync(c:Context,uid:String,records:List<BusinessRecord>){
        if(prefs(c).getString("uid","")!=uid)clear(c)
        val previous=stored(c)
        val next=records.filter{it.kind in setOf("booking","service","reminder")&&!it.closed&&!it.archived}.associate{it.id to it.date}
        previous.forEach{(id,date)->if(next[id]!=date){
            alarms(c).cancel(pending(c,id));notifications(c).cancel(id,1)
            prefs(c).edit().remove(deliveredKey(c,id)).apply()
        }}
        prefs(c).edit().putString("uid",uid).putString("alarms",JSONObject(next).toString()).apply()
        if(previous!=next)rearm(c)
    }
    fun exactAllowed(c:Context)=Build.VERSION.SDK_INT<31 || alarms(c).canScheduleExactAlarms()
    fun rearm(c:Context){
        if(prefs(c).getString("uid","").isNullOrBlank())return
        val a=alarms(c)
        // Include overdue reminders. If permission was missing, try again on app resume.
        stored(c).forEach{(id,time)->
            if(delivered(c,id,time))return@forEach
            val due=maxOf(time,System.currentTimeMillis()+1000)
            val p=pending(c,id)
            if(exactAllowed(c)) {
                if(runCatching{a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,p)}.isFailure)
                    runCatching{a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,p)}
            } else runCatching{a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,p)}
        }
    }
    fun notify(c:Context,id:String){
        val date=stored(c)[id]?:return
        if(date>System.currentTimeMillis() || delivered(c,id,date))return
        if(Build.VERSION.SDK_INT>=33 && ContextCompat.checkSelfPermission(c,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
        val n=notifications(c)
        if(!n.areNotificationsEnabled())return
        if(Build.VERSION.SDK_INT>=26){
            n.createNotificationChannel(NotificationChannel(CHANNEL,"Tractor Book reminders",NotificationManager.IMPORTANCE_HIGH))
            if(n.getNotificationChannel(CHANNEL)?.importance==NotificationManager.IMPORTANCE_NONE)return
        }
        val launch=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).setAction(OPEN_ACTION)
            .setData(Uri.parse("tractorbook://reminder/$id")).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        n.notify(id,1,NotificationCompat.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Tractor Book • रिमाइंडर")
            .setContentText("रिमाइंडर का समय हो गया। विवरण व WhatsApp खोलने के लिए टैप करें।")
            .setPriority(NotificationCompat.PRIORITY_HIGH).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(launch).build())
        prefs(c).edit().putLong(deliveredKey(c,id),date).apply()
    }
}
class BusinessAlarmReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){intent.data?.lastPathSegment?.let{BusinessReminders.notify(context,it)}}
}
class BusinessBootReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){if(intent.action in listOf(Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED,"android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"))BusinessReminders.rearm(context)}
}
